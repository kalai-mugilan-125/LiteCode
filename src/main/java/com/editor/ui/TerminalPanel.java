package com.editor.ui;

import com.editor.core.EditorContext;
import com.editor.exec.CliExecutionStrategy;
import com.editor.exec.ProcessRunner;
import com.editor.exec.ShellType;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

import java.io.File;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Interactive terminal panel embedded in the editor.
 *
 * <h3>Features:</h3>
 * <ul>
 * <li><b>Run / Stop</b> — execute the active file or any custom CLI
 * command</li>
 * <li><b>Live stdin</b> — type while a program is running to send stdin
 * input</li>
 * <li><b>Command history</b> — navigate previous commands with ↑ / ↓ arrow
 * keys</li>
 * <li><b>ANSI color parser</b> — recognizes common SGR escape codes and maps
 * them
 * to JavaFX CSS colors in the output flow</li>
 * <li><b>Capacity guard</b> — removes oldest lines when output exceeds 4,000
 * nodes
 * to prevent unbounded memory growth</li>
 * <li><b>Working directory display</b> — shows {@code [~/dir] $} prompt
 * prefix</li>
 * </ul>
 */
public final class TerminalPanel extends VBox {

    private static final Logger LOG = Logger.getLogger(TerminalPanel.class.getName());

    /** Maximum number of Text nodes in the output flow before trimming. */
    private static final int MAX_OUTPUT_NODES = 4_000;

    /** Number of nodes removed when the cap is exceeded (trim in batches). */
    private static final int TRIM_BATCH = 200;

    /** Maximum command-history entries kept. */
    private static final int HISTORY_LIMIT = 100;

    /** Matches ANSI SGR escape sequences: {@code ESC [ <params> m}. */
    private static final Pattern ANSI_SGR = Pattern.compile("\u001B\\[(\\d*(?:;\\d+)*)m");

    // ── Dependencies ──────────────────────────────────────────────────────────

    private final EditorContext ctx;
    private final EditorTabPane editorTabPane;

    // ── UI nodes ──────────────────────────────────────────────────────────────

    private final TextFlow outputFlow;
    private final ScrollPane scrollPane;
    private final TextField inputField;
    private final Button runBtn;
    private final Button stopBtn;
    private final Label statusLabel;
    private final CheckBox autoScrollCheck;

    // ── State ─────────────────────────────────────────────────────────────────

    private final Deque<String> commandHistory = new ArrayDeque<>();
    private String historyDraft = "";
    private int historyOffset = 0; // 0 = present, positive = into past

    private File currentDirectory;
    private Label promptLabel;
    private ComboBox<ShellType> shellComboBox;

    // ── Constructor ───────────────────────────────────────────────────────────

    public TerminalPanel(EditorContext ctx, EditorTabPane editorTabPane) {
        this.ctx = ctx;
        this.editorTabPane = editorTabPane;

        setSpacing(0);
        getStyleClass().add("terminal-panel");

        // ── Output area ────────────────────────────────────────────────────────
        outputFlow = new TextFlow();
        outputFlow.getStyleClass().add("terminal-output-flow");

        scrollPane = new ScrollPane(outputFlow);
        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("terminal-scroll");
        VBox.setVgrow(scrollPane, Priority.ALWAYS);

        // ── Header bar ─────────────────────────────────────────────────────────
        shellComboBox = new ComboBox<>(FXCollections.observableArrayList(ShellType.values()));
        shellComboBox.getStyleClass().add("terminal-shell-combo");
        shellComboBox.setValue(CliExecutionStrategy.INSTANCE.getActiveShell());
        shellComboBox.setOnAction(e -> {
            CliExecutionStrategy.INSTANCE.setActiveShell(shellComboBox.getValue());
            updatePrompt();
        });

        runBtn = new Button("▶  Run");
        runBtn.getStyleClass().add("btn-run");
        runBtn.setId("terminal-run-btn");
        runBtn.setOnAction(e -> runActiveFile());

        stopBtn = new Button("■  Stop");
        stopBtn.getStyleClass().add("btn-stop");
        stopBtn.setId("terminal-stop-btn");
        stopBtn.setDisable(true);
        stopBtn.setOnAction(e -> stopExecution());

        Button clearBtn = new Button("⌫ Clear");
        clearBtn.getStyleClass().add("btn-secondary");
        clearBtn.setId("terminal-clear-btn");
        clearBtn.setOnAction(e -> outputFlow.getChildren().clear());

        Button syncDirBtn = new Button("📁 Sync Dir");
        syncDirBtn.getStyleClass().add("btn-secondary");
        syncDirBtn.setOnAction(e -> syncDirectoryToActiveFile());

        autoScrollCheck = new CheckBox("Auto-scroll");
        autoScrollCheck.setSelected(true);
        autoScrollCheck.getStyleClass().add("terminal-checkbox");

        statusLabel = new Label("● Idle");
        statusLabel.getStyleClass().add("terminal-status-idle");

        Label titleLabel = new Label("TERMINAL");
        titleLabel.getStyleClass().add("terminal-title-label");

        HBox headerLeft = new HBox(8, titleLabel, shellComboBox, runBtn, stopBtn, clearBtn, syncDirBtn);
        headerLeft.setAlignment(Pos.CENTER_LEFT);

        HBox headerRight = new HBox(10, autoScrollCheck, statusLabel);
        headerRight.setAlignment(Pos.CENTER_RIGHT);
        HBox.setHgrow(headerRight, Priority.ALWAYS);

        HBox header = new HBox(8, headerLeft, headerRight);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("terminal-header");
        header.setPadding(new Insets(5, 10, 5, 10));

        // ── Input bar ──────────────────────────────────────────────────────────
        promptLabel = new Label("$");
        promptLabel.getStyleClass().add("terminal-prompt-label");

        inputField = new TextField();
        inputField.setId("terminal-input");
        inputField.setPromptText("Enter command or stdin...");
        inputField.getStyleClass().add("terminal-input-field");
        HBox.setHgrow(inputField, Priority.ALWAYS);

        Button sendBtn = new Button("↵ Send");
        sendBtn.getStyleClass().add("btn-secondary");
        sendBtn.setId("terminal-send-btn");
        sendBtn.setOnAction(e -> handleInput());
        inputField.setOnAction(e -> handleInput());

        // ↑ / ↓ command history navigation
        inputField.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.UP) {
                navigateHistory(-1);
                e.consume();
            } else if (e.getCode() == KeyCode.DOWN) {
                navigateHistory(+1);
                e.consume();
            }
        });

        HBox inputBar = new HBox(8, promptLabel, inputField, sendBtn);
        inputBar.setAlignment(Pos.CENTER_LEFT);
        inputBar.getStyleClass().add("terminal-input-bar");
        inputBar.setPadding(new Insets(5, 10, 5, 10));

        getChildren().addAll(header, scrollPane, inputBar);

        // ── Wire process output ────────────────────────────────────────────────
        ctx.getProcessRunner().setOutputConsumer(this::appendOutput);

        // Print welcome banner
        appendInfo("LiteCode Terminal — type a command or press ▶ Run  (F5)");

        currentDirectory = ctx.getFileSystem().getWorkspaceRoot().toFile();
        updatePrompt();
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /** Saves the active file then runs it via the configured language runner. */
    public void runActiveFile() {
        Path activePath = editorTabPane.getActiveFilePath();
        if (activePath == null) {
            appendOutput(ProcessRunner.LineType.STDERR, "[Error] No active file to run.");
            return;
        }

        editorTabPane.saveActiveFile();

        File file = activePath.toFile();
        String command = ctx.getLanguageCommandMap().resolveCommand(file);
        if (command == null) {
            appendOutput(ProcessRunner.LineType.STDERR,
                    "[Error] No runner configured for: " + file.getName()
                            + "  (check languages.json)");
            return;
        }

        setRunningState(true, file.getName());
        ctx.getProcessRunner().runCommand(command, file.getParentFile());
    }

    /** Forcibly stops the running process. */
    public void stopExecution() {
        ctx.getProcessRunner().stop();
    }

    // ── Private: input handling ───────────────────────────────────────────────

    private void handleInput() {
        String raw = inputField.getText();
        if (raw == null || raw.isBlank())
            return;
        String input = raw.strip();
        inputField.clear();

        // Push to history (avoid duplicates at head)
        if (commandHistory.isEmpty() || !commandHistory.peek().equals(input)) {
            commandHistory.push(input);
            if (commandHistory.size() > HISTORY_LIMIT)
                commandHistory.pollLast();
        }
        historyOffset = 0;
        historyDraft = "";

        ProcessRunner runner = ctx.getProcessRunner();
        if (runner.isRunning()) {
            // Forward as stdin to the live process
            runner.sendInput(input);
        } else {
            // Check for internal commands (cd, cls)
            if (handleInternalCommand(input)) {
                return;
            }

            // Execute as a new CLI command
            setRunningState(true, input);
            String currentPrompt = CliExecutionStrategy.INSTANCE.getActiveShell()
                    .generatePrompt(currentDirectory.getAbsolutePath());
            runner.runCommand(input, currentDirectory, currentPrompt);
        }
    }

    private boolean handleInternalCommand(String input) {
        String lower = input.toLowerCase();
        if (lower.equals("cls") || lower.equals("clear")) {
            outputFlow.getChildren().clear();
            return true;
        }

        if (lower.startsWith("cd ") || lower.startsWith("chdir ") || lower.equals("cd..")) {
            String target = input.substring(input.indexOf(' ') + 1).strip();
            if (lower.equals("cd.."))
                target = "..";

            String promptPrefix = CliExecutionStrategy.INSTANCE.getActiveShell()
                    .generatePrompt(currentDirectory.getAbsolutePath());
            appendStyledLine(promptPrefix + input + "\n", getCommandColor(), false);

            File targetDir = new File(currentDirectory, target);
            // Handle absolute paths
            if (new File(target).isAbsolute()) {
                targetDir = new File(target);
            }

            try {
                targetDir = targetDir.getCanonicalFile();
                if (targetDir.exists() && targetDir.isDirectory()) {
                    currentDirectory = targetDir;
                    updatePrompt();
                } else {
                    appendOutput(ProcessRunner.LineType.STDERR, "The system cannot find the path specified.");
                }
            } catch (Exception e) {
                appendOutput(ProcessRunner.LineType.STDERR, "Invalid path.");
            }
            return true;
        }

        // Handle drive letter change (e.g. D:)
        if (input.matches("^[a-zA-Z]:$")) {
            String promptPrefix = CliExecutionStrategy.INSTANCE.getActiveShell()
                    .generatePrompt(currentDirectory.getAbsolutePath());
            appendStyledLine(promptPrefix + input + "\n", getCommandColor(), false);

            File drive = new File(input + "\\");
            if (drive.exists() && drive.isDirectory()) {
                currentDirectory = drive;
                updatePrompt();
            } else {
                appendOutput(ProcessRunner.LineType.STDERR, "The system cannot find the drive specified.");
            }
            return true;
        }

        return false;
    }

    private void updatePrompt() {
        if (currentDirectory != null) {
            String p = CliExecutionStrategy.INSTANCE.getActiveShell()
                    .generatePrompt(currentDirectory.getAbsolutePath());
            promptLabel.setText(p);
        }
    }

    private void syncDirectoryToActiveFile() {
        Path activePath = editorTabPane.getActiveFilePath();
        if (activePath != null && activePath.getParent() != null) {
            currentDirectory = activePath.getParent().toFile();
            updatePrompt();
            appendInfo("Terminal directory synced to: " + currentDirectory.getAbsolutePath());
        } else {
            appendOutput(ProcessRunner.LineType.STDERR, "[Error] No active file to sync with.");
        }
    }

    /** Navigates command history: {@code direction} is -1 (older) or +1 (newer). */
    private void navigateHistory(int direction) {
        if (commandHistory.isEmpty())
            return;
        String[] history = commandHistory.toArray(new String[0]);

        if (direction == -1) {
            // Going back in history
            if (historyOffset == 0) {
                historyDraft = inputField.getText(); // save current draft
            }
            historyOffset = Math.min(historyOffset + 1, history.length);
        } else {
            // Going forward (toward present)
            historyOffset = Math.max(historyOffset - 1, 0);
        }

        if (historyOffset == 0) {
            inputField.setText(historyDraft);
        } else {
            inputField.setText(history[historyOffset - 1]);
        }
        Platform.runLater(() -> inputField.positionCaret(inputField.getText().length()));
    }

    // ── Private: output rendering ─────────────────────────────────────────────

    private String getCommandColor() {
        return ThemeManager.isDark() ? "#38bdf8" : "#0969da";
    }

    private String getErrorColor() {
        return ThemeManager.isDark() ? "#f87171" : "#cf222e";
    }

    private String getSystemInfoColor() {
        return ThemeManager.isDark() ? "#fbbf24" : "#9a6700";
    }

    private String getDefaultTextColor() {
        return ThemeManager.isDark() ? "#d4d4d4" : "#1f2328";
    }

    private String getInfoColor() {
        return ThemeManager.isDark() ? "#7ca668" : "#1a7f37";
    }

    /**
     * Appends a line of output from the process runner to the terminal output flow.
     *
     * <p>
     * Must be called on the FX Application Thread (ensured by
     * {@link ProcessRunner}).
     *
     * @param type the category of the line (for color-coding)
     * @param line the raw line of text (may contain ANSI escape codes)
     */
    private void appendOutput(ProcessRunner.LineType type, String line) {
        switch (type) {
            case COMMAND -> appendStyledLine(line + "\n", getCommandColor(), false);
            case STDERR -> appendAnsiLine(line + "\n", getErrorColor());
            case SYSTEM_INFO -> {
                appendStyledLine(line + "\n", getSystemInfoColor(), false);
                setRunningState(false, null);
            }
            default -> appendAnsiLine(line + "\n", getDefaultTextColor());
        }

        // Trim if over capacity
        if (outputFlow.getChildren().size() > MAX_OUTPUT_NODES) {
            outputFlow.getChildren().remove(0, TRIM_BATCH);
        }

        if (autoScrollCheck.isSelected()) {
            scrollPane.setVvalue(1.0);
        }
    }

    private void appendInfo(String message) {
        appendStyledLine(message + "\n", getInfoColor(), false);
    }

    /**
     * Parses ANSI SGR escape sequences in {@code rawLine} and produces styled
     * {@link Text} spans with matching JavaFX fill colors.
     *
     * <p>
     * Only color codes (30–37, 90–97 standard palette) are handled.
     * Bold and other attributes are ignored.
     *
     * @param rawLine       the text that may contain {@code ESC[...m} sequences
     * @param fallbackColor the CSS color to use for unstyled segments
     */
    private void appendAnsiLine(String rawLine, String fallbackColor) {
        Matcher m = ANSI_SGR.matcher(rawLine);
        int last = 0;
        String currentColor = fallbackColor;

        while (m.find()) {
            // Emit text before this escape sequence
            if (m.start() > last) {
                String segment = rawLine.substring(last, m.start());
                if (!segment.isEmpty())
                    appendStyledLine(segment, currentColor, false);
            }

            // Parse SGR code
            currentColor = resolveAnsiColor(m.group(1), fallbackColor, currentColor);
            last = m.end();
        }

        // Remaining text after last escape
        if (last < rawLine.length()) {
            appendStyledLine(rawLine.substring(last), currentColor, false);
        }
    }

    /**
     * Appends a styled {@link Text} node to the output flow.
     *
     * @param text  the string to append
     * @param color a CSS color string (hex or named)
     * @param bold  whether to apply bold weight
     */
    private void appendStyledLine(String text, String color, boolean bold) {
        Text node = new Text(text);
        String style = "-fx-fill:" + color + "; -fx-font-family: 'Consolas','Courier New',monospace;"
                + " -fx-font-size: 13px;"
                + (bold ? " -fx-font-weight: bold;" : "");
        node.setStyle(style);
        outputFlow.getChildren().add(node);
    }

    /**
     * Maps an ANSI SGR parameter string to a hex color.
     *
     * <p>
     * Only handles 8-color (30–37, 40–47) and bright-color (90–97, 100–107)
     * palettes.
     *
     * @param params       semicolon-separated SGR codes (e.g. {@code "1;32"})
     * @param fallback     default color when reset (code 0)
     * @param currentColor the current color (returned unchanged on unrecognized
     *                     codes)
     * @return the resolved CSS color string
     */
    private static String resolveAnsiColor(String params, String fallback, String currentColor) {
        for (String part : params.split(";")) {
            try {
                int code = part.isBlank() ? 0 : Integer.parseInt(part.strip());
                String mapped = ANSI_COLOR_MAP[Math.min(code, ANSI_COLOR_MAP.length - 1)];
                if (mapped != null) {
                    if (code == 0)
                        return fallback; // reset
                    return mapped;
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return currentColor;
    }

    // ── ANSI standard palette (indexes 0–107) ─────────────────────────────────
    // null = unknown / ignore
    private static final String[] ANSI_COLOR_MAP = buildAnsiColorMap();

    private static String[] buildAnsiColorMap() {
        String[] m = new String[108];
        m[0] = null; // reset — caller uses fallback
        // Standard foreground (30–37)
        m[30] = "#4a4a4a";
        m[31] = "#f87171";
        m[32] = "#86efac";
        m[33] = "#fde68a";
        m[34] = "#60a5fa";
        m[35] = "#c084fc";
        m[36] = "#67e8f9";
        m[37] = "#d4d4d4";
        // Bright foreground (90–97)
        m[90] = "#737373";
        m[91] = "#fc8181";
        m[92] = "#bbf7d0";
        m[93] = "#fef08a";
        m[94] = "#93c5fd";
        m[95] = "#d8b4fe";
        m[96] = "#a5f3fc";
        m[97] = "#ffffff";
        return m;
    }

    // ── Private: state management ─────────────────────────────────────────────

    private void setRunningState(boolean isRunning, String target) {
        runBtn.setDisable(isRunning);
        stopBtn.setDisable(!isRunning);
        if (isRunning) {
            statusLabel.setText("● Running" + (target != null ? ": " + target : ""));
            statusLabel.getStyleClass().setAll("terminal-status-running");
        } else {
            statusLabel.setText("● Idle");
            statusLabel.getStyleClass().setAll("terminal-status-idle");
        }
    }

    private File resolveWorkDir() {
        return currentDirectory;
    }
}
