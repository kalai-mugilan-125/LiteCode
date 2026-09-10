package com.editor.ui;

import com.editor.core.EditorContext;
import javafx.application.Platform;
import javafx.geometry.Orientation;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

import java.io.File;

/**
 * Root layout of the LiteCode editor window.
 *
 * <h3>Layout structure:</h3>
 * <pre>
 * ┌────────────────────────────────────────────────┐
 * │  MenuBar                                       │
 * ├──────────┬─────────────────────────────────────┤
 * │          │  EditorTabPane (code editor)         │
 * │ FileTree │───────────────────────────────────── │
 * │  Panel   │  TerminalPanel (interactive CLI)     │
 * ├──────────┴─────────────────────────────────────┤
 * │  StatusBar                                     │
 * └────────────────────────────────────────────────┘
 * </pre>
 *
 * <p>Uses {@link EditorContext} as the single wiring point for all sub-components.
 */
public final class MainLayout extends BorderPane {

    private final Stage         stage;
    private final EditorContext ctx;

    private final EditorTabPane editorTabPane;
    private final FileTreePanel fileTreePanel;
    private final TerminalPanel terminalPanel;
    private final StatusBar     statusBar;

    private boolean awaitingChordK = false;
    private long    chordKTimestamp = 0;

    public MainLayout(Stage stage, EditorContext ctx) {
        this.stage = stage;
        this.ctx   = ctx;

        this.editorTabPane = new EditorTabPane(ctx);
        this.fileTreePanel = new FileTreePanel(ctx, editorTabPane);
        this.fileTreePanel.setOnOpenFolderAction(this::openFolderDialog);
        this.terminalPanel = new TerminalPanel(ctx, editorTabPane);
        this.statusBar     = new StatusBar(ctx);

        // ── Top: menu bar ─────────────────────────────────────────────────────
        setTop(buildMenuBar());

        // ── Centre: [file tree | [editor / terminal]] ─────────────────────────
        SplitPane vertSplit = new SplitPane();
        vertSplit.setOrientation(Orientation.VERTICAL);
        vertSplit.getItems().addAll(editorTabPane, terminalPanel);
        vertSplit.setDividerPositions(0.68);

        SplitPane horizSplit = new SplitPane();
        horizSplit.setOrientation(Orientation.HORIZONTAL);
        horizSplit.getItems().addAll(fileTreePanel, vertSplit);
        horizSplit.setDividerPositions(0.22);

        setCenter(horizSplit);

        // ── Bottom: status bar ────────────────────────────────────────────────
        setBottom(statusBar);

        // ── Global keyboard shortcuts ─────────────────────────────────────────
        registerShortcuts();

        // Open VS Code-style Welcome / Entry Point tab on launch
        editorTabPane.openWelcomeTab(this::openFileDialog, this::openFolderDialog, () -> editorTabPane.newFile());
    }

    // ── Menu bar ──────────────────────────────────────────────────────────────

    private MenuBar buildMenuBar() {
        MenuBar bar = new MenuBar();

        // ── File menu ──────────────────────────────────────────────────────────
        Menu fileMenu = new Menu("_File");

        MenuItem newFile = menuItem("New File", KeyCode.N, KeyCombination.CONTROL_DOWN,
                () -> editorTabPane.newFile());

        MenuItem openFile = menuItem("Open File...", KeyCode.O, KeyCombination.CONTROL_DOWN,
                this::openFileDialog);

        MenuItem openFolder = menuItem("Open Folder...", null, null,
                this::openFolderDialog);

        MenuItem welcomePage = menuItem("Welcome Page", null, null,
                () -> editorTabPane.openWelcomeTab(this::openFileDialog, this::openFolderDialog, () -> editorTabPane.newFile()));

        MenuItem save = menuItem("Save", KeyCode.S, KeyCombination.CONTROL_DOWN,
                () -> editorTabPane.saveActiveFile());

        MenuItem closeFile = menuItem("Close File", KeyCode.W, KeyCombination.CONTROL_DOWN,
                () -> editorTabPane.closeActiveTab());

        MenuItem exit = menuItem("Exit", null, null, () -> {
            shutdown();
            Platform.exit();
        });

        fileMenu.getItems().addAll(newFile, openFile, openFolder, welcomePage,
                new SeparatorMenuItem(), save, closeFile, new SeparatorMenuItem(), exit);

        // ── Edit menu ─────────────────────────────────────────────────────────
        Menu editMenu = new Menu("_Edit");
        // These items delegate to the active CodeArea via scene-level events
        MenuItem undo = menuItem("Undo", KeyCode.Z, KeyCombination.CONTROL_DOWN, null);
        MenuItem redo = menuItem("Redo", KeyCode.Y, KeyCombination.CONTROL_DOWN, null);

        CheckMenuItem preventExternalPaste = new CheckMenuItem("Prevent External Copy-Paste");
        preventExternalPaste.setSelected(com.editor.security.ClipboardGuard.isBlockExternalPasteEnabled());
        preventExternalPaste.setOnAction(e -> com.editor.security.ClipboardGuard.setBlockExternalPasteEnabled(preventExternalPaste.isSelected()));

        editMenu.getItems().addAll(undo, redo, new SeparatorMenuItem(), preventExternalPaste);

        // ── View menu ─────────────────────────────────────────────────────────
        Menu viewMenu = new Menu("_View");
        MenuItem refreshTree = menuItem("Refresh Explorer", null, null,
                () -> fileTreePanel.refresh());

        Menu themeStyleMenu = createThemeStyleMenu();

        viewMenu.getItems().addAll(refreshTree, new SeparatorMenuItem(), themeStyleMenu);

        // ── Run menu ──────────────────────────────────────────────────────────
        Menu runMenu = new Menu("_Run");

        MenuItem run = menuItem("Run Active File", KeyCode.F5, null,
                () -> terminalPanel.runActiveFile());

        MenuItem stop = new MenuItem("Stop Execution");
        stop.setAccelerator(new KeyCodeCombination(KeyCode.F5, KeyCombination.SHIFT_DOWN));
        stop.setOnAction(e -> terminalPanel.stopExecution());

        runMenu.getItems().addAll(run, stop);

        // ── Help menu ─────────────────────────────────────────────────────────
        Menu helpMenu = new Menu("_Help");
        MenuItem helpWelcome = menuItem("Welcome", null, null,
                () -> editorTabPane.openWelcomeTab(this::openFileDialog, this::openFolderDialog, () -> editorTabPane.newFile()));
        MenuItem about = menuItem("About LiteCode", null, null, this::showAbout);
        helpMenu.getItems().addAll(helpWelcome, about);

        bar.getMenus().addAll(fileMenu, editMenu, viewMenu, runMenu, helpMenu);
        return bar;
    }

    // ── Keyboard shortcuts ────────────────────────────────────────────────────

    private void openFileDialog() {
        FileChooser fc = new FileChooser();
        fc.setTitle("Open File");
        File f = fc.showOpenDialog(stage);
        if (f != null) editorTabPane.openFile(f.toPath());
    }

    private void openFolderDialog() {
        DirectoryChooser dc = new DirectoryChooser();
        dc.setTitle("Select Workspace Folder");
        File dir = dc.showDialog(stage);
        if (dir != null) fileTreePanel.setRootPath(dir.toPath());
    }

    private void registerShortcuts() {
        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            boolean isCtrl = event.isControlDown();
            long now = System.currentTimeMillis();
            boolean chordActive = awaitingChordK && (now - chordKTimestamp < 2500);

            // Handle Ctrl+K chord start
            if (isCtrl && event.getCode() == KeyCode.K) {
                awaitingChordK = true;
                chordKTimestamp = now;
                event.consume();
                return;
            }

            // Handle Ctrl+K + Ctrl+O (or Ctrl+K followed by O)
            if (chordActive && event.getCode() == KeyCode.O) {
                awaitingChordK = false;
                openFileDialog();
                event.consume();
                return;
            }

            if (event.getCode() != KeyCode.CONTROL && event.getCode() != KeyCode.SHIFT) {
                awaitingChordK = false;
            }

            if (event.getCode() == KeyCode.F5) {
                if (event.isShiftDown()) terminalPanel.stopExecution();
                else                    terminalPanel.runActiveFile();
                event.consume();
            } else if (isCtrl && event.getCode() == KeyCode.T) {
                ThemeManager.toggleTheme(getScene());
                event.consume();
            } else if (isCtrl && event.getCode() == KeyCode.W) {
                editorTabPane.closeActiveTab();
                event.consume();
            } else if (isCtrl && event.getCode() == KeyCode.O) {
                openFileDialog();
                event.consume();
            }
        });
    }

    // ── About dialog ──────────────────────────────────────────────────────────

    private void showAbout() {
        Alert dlg = new Alert(Alert.AlertType.INFORMATION);
        dlg.setTitle("About LiteCode");
        dlg.setHeaderText("LiteCode — Lightweight Code Editor v1.0");
        dlg.setContentText(
                "Architecture:  Pure OOP · JavaFX 21 · RichTextFX\n" +
                "Security:      Sandboxed file system · Atomic writes · No path traversal\n" +
                "Execution:     CLI-based · Strategy pattern · Full ANSI terminal\n" +
                "Languages:     Java · Python · C/C++ · JavaScript · TypeScript\n" +
                "               Rust · Go · Ruby · Shell · Kotlin\n\n" +
                "Zero AI · Zero telemetry · Zero network connections\n" +
                "Memory target: < 150 MB active JVM"
        );
        dlg.showAndWait();
    }

    // ── Lifecycle ─────────────────────────────────────────────────────────────

    /** Shuts down all services; call on window close. */
    public void shutdown() {
        ctx.shutdown();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private static MenuItem menuItem(String label, KeyCode key,
                                     KeyCombination.Modifier modifier,
                                     Runnable action) {
        MenuItem item = new MenuItem(label);
        if (key != null) {
            item.setAccelerator(modifier != null
                    ? new KeyCodeCombination(key, modifier)
                    : new KeyCodeCombination(key));
        }
        if (action != null) {
            item.setOnAction(e -> action.run());
        }
        return item;
    }

    private Menu createThemeStyleMenu() {
        Menu themeStyleMenu = new Menu("Theme Style");
        ToggleGroup styleGroup = new ToggleGroup();

        RadioMenuItem coloredItem = new RadioMenuItem("Colored");
        coloredItem.setToggleGroup(styleGroup);
        coloredItem.setSelected(ThemeManager.getHighlightingMode() == ThemeManager.HighlightingMode.COLORED);
        coloredItem.setOnAction(e -> ThemeManager.setHighlightingMode(getScene(), ThemeManager.HighlightingMode.COLORED));

        RadioMenuItem boldItem = new RadioMenuItem("Bold (Monochrome)");
        boldItem.setToggleGroup(styleGroup);
        boldItem.setSelected(ThemeManager.getHighlightingMode() == ThemeManager.HighlightingMode.BOLD);
        boldItem.setOnAction(e -> ThemeManager.setHighlightingMode(getScene(), ThemeManager.HighlightingMode.BOLD));

        themeStyleMenu.setOnShowing(e -> {
            coloredItem.setSelected(ThemeManager.getHighlightingMode() == ThemeManager.HighlightingMode.COLORED);
            boldItem.setSelected(ThemeManager.getHighlightingMode() == ThemeManager.HighlightingMode.BOLD);
        });

        themeStyleMenu.getItems().addAll(coloredItem, boldItem);
        return themeStyleMenu;
    }
}

