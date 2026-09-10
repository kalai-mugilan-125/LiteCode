package com.editor.ui;

import com.editor.core.EditorContext;
import com.editor.core.EditorEvent;
import com.editor.model.FileEditorModel;
import com.editor.security.ClipboardGuard;
import com.editor.security.SecureFileSystem;
import com.editor.security.SecurityViolationException;
import com.editor.syntax.UniversalSyntaxHighlighter;
import javafx.application.Platform;
import javafx.scene.control.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import org.fxmisc.flowless.VirtualizedScrollPane;
import org.fxmisc.richtext.CodeArea;
import org.fxmisc.richtext.LineNumberFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.*;
import java.util.logging.Logger;

/**
 * Multi-tab code editor pane.
 *
 * <h3>OOP responsibilities:</h3>
 * <ul>
 *   <li>Manages the lifecycle of {@link FileEditorModel} objects (data)</li>
 *   <li>Creates and owns the {@link CodeArea} widgets (view)</li>
 *   <li>Uses {@link SecureFileSystem} for all file I/O</li>
 *   <li>Publishes events via {@link com.editor.core.EventBus}</li>
 * </ul>
 *
 * <p>This class never does raw {@code Files.readString} or {@code Files.writeString}
 * — every I/O operation goes through the secure file system.
 */
public final class EditorTabPane extends TabPane {

    private static final Logger LOG = Logger.getLogger(EditorTabPane.class.getName());

    /** Associates each JavaFX Tab with its corresponding data model. */
    private final Map<Tab, FileEditorModel> modelMap = new LinkedHashMap<>();

    private final EditorContext ctx;
    private final SecureFileSystem fs;
    private int untitledCounter = 1;

    // ── Constructor ───────────────────────────────────────────────────────────

    public EditorTabPane(EditorContext ctx) {
        this.ctx = ctx;
        this.fs  = ctx.getFileSystem();

        setTabClosingPolicy(TabClosingPolicy.ALL_TABS);

        // Publish active-file-changed events when the selected tab changes
        getSelectionModel().selectedItemProperty().addListener((obs, old, now) -> {
            if (now != null && modelMap.containsKey(now)) {
                FileEditorModel model = modelMap.get(now);
                ctx.getEventBus().publish(EditorEvent.ACTIVE_FILE_CHANGED, model.getFilePath());
                ctx.getEventBus().publish(EditorEvent.LANGUAGE_CHANGED,
                        ctx.getLanguageCommandMap().getLanguageName(
                                model.getFilePath() != null ? model.getFilePath().toFile() : null));
            } else {
                ctx.getEventBus().publish(EditorEvent.ACTIVE_FILE_CHANGED, null);
                ctx.getEventBus().publish(EditorEvent.LANGUAGE_CHANGED, "Plain Text");
            }
        });
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Opens a file in a new tab, or focuses its existing tab if already open.
     *
     * <p>All file reading is delegated to {@link SecureFileSystem#readFile}.
     *
     * @param path the file path to open
     */
    public void openFile(Path path) {
        Path canonical = path.toAbsolutePath().normalize();

        // Focus existing tab if the file is already open
        for (Map.Entry<Tab, FileEditorModel> entry : modelMap.entrySet()) {
            if (entry.getValue().matchesPath(canonical)) {
                getSelectionModel().select(entry.getKey());
                return;
            }
        }

        try {
            String content = fs.readFile(canonical);
            FileEditorModel model = new FileEditorModel(canonical,
                    canonical.getFileName().toString(), content);
            createAndAddTab(model, content);
            ctx.getEventBus().publish(EditorEvent.FILE_OPENED, canonical);
        } catch (SecurityViolationException ex) {
            showError("Security Error", "Access denied:\n" + ex.getMessage());
        } catch (IOException ex) {
            showError("Read Error", "Failed to read file:\n" + ex.getMessage());
        }
    }

    /** Opens the VS Code-style Welcome / Entry Point tab. */
    public void openWelcomeTab(Runnable onOpenFile, Runnable onOpenFolder, Runnable onNewFile) {
        for (Tab tab : getTabs()) {
            if ("Welcome".equals(tab.getText())) {
                getSelectionModel().select(tab);
                return;
            }
        }

        Tab welcomeTab = new Tab("Welcome");
        welcomeTab.setContent(new WelcomeView(onOpenFile, onOpenFolder, onNewFile));
        getTabs().add(0, welcomeTab);
        getSelectionModel().select(welcomeTab);
    }

    /** Creates a new unsaved buffer tab with default text. */
    public void newFile() {
        String name  = "Untitled-" + (untitledCounter++);
        FileEditorModel model = new FileEditorModel(name);
        createAndAddTab(model, "");
    }

    /**
     * Saves the currently active file. If the file is untitled, prompts for a name.
     *
     * @return {@code true} if the file was saved successfully
     */
    public boolean saveActiveFile() {
        Tab active = getSelectionModel().getSelectedItem();
        if (active == null || !modelMap.containsKey(active)) return false;
        return saveFile(modelMap.get(active));
    }

    /**
     * Closes the currently active tab (invoked by Ctrl+W or File -> Close File).
     */
    public void closeActiveTab() {
        Tab active = getSelectionModel().getSelectedItem();
        if (active != null) {
            if (active.getOnCloseRequest() != null) {
                javafx.event.Event event = new javafx.event.Event(Tab.TAB_CLOSE_REQUEST_EVENT);
                active.getOnCloseRequest().handle(event);
                if (event.isConsumed()) {
                    return; // Cancelled by user
                }
            }
            if (active.getOnClosed() != null) {
                active.getOnClosed().handle(new javafx.event.Event(Tab.CLOSED_EVENT));
            }
            getTabs().remove(active);
        }
    }


    /**
     * Saves a specific file editor model to disk via the secure file system.
     *
     * @param model the model whose content to save
     * @return {@code true} if saved successfully
     */
    public boolean saveFile(FileEditorModel model) {
        if (model == null) return false;

        // If untitled, prompt for a file name
        if (model.getFilePath() == null) {
            TextInputDialog dlg = new TextInputDialog("Main.java");
            dlg.setTitle("Save File");
            dlg.setHeaderText("Enter file name");
            dlg.setContentText("File name:");
            Optional<String> result = dlg.showAndWait();
            if (result.isEmpty() || result.get().trim().isEmpty()) return false;

            try {
                Path target = fs.resolveSafe(fs.getWorkspaceRoot(), result.get().trim());
                doSave(model, target);
            } catch (SecurityViolationException ex) {
                showError("Security Error", ex.getMessage());
                return false;
            } catch (IOException ex) {
                showError("Save Error", ex.getMessage());
                return false;
            }
        } else {
            try {
                doSave(model, model.getFilePath());
            } catch (IOException ex) {
                showError("Save Error", ex.getMessage());
                return false;
            }
        }
        return true;
    }

    /** Returns the file path of the currently active editor, or {@code null}. */
    public Path getActiveFilePath() {
        Tab active = getSelectionModel().getSelectedItem();
        if (active != null && modelMap.containsKey(active)) {
            return modelMap.get(active).getFilePath();
        }
        return null;
    }

    // ── Private: tab creation ─────────────────────────────────────────────────

    private void createAndAddTab(FileEditorModel model, String initialText) {
        Tab tab = new Tab(model.getTabLabel());
        model.setContent(initialText);   // sync model content

        CodeArea codeArea = buildCodeArea(model, tab);

        VirtualizedScrollPane<CodeArea> scrollPane = new VirtualizedScrollPane<>(codeArea);
        VBox.setVgrow(scrollPane, Priority.ALWAYS);
        tab.setContent(scrollPane);

        // Hook tab close behavior
        tab.setOnCloseRequest(e -> {
            if (model.isDirty()) {
                Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                        "Save changes to '" + model.getDisplayName() + "' before closing?",
                        ButtonType.YES, ButtonType.NO, ButtonType.CANCEL);
                alert.setTitle("Unsaved Changes");
                alert.showAndWait().ifPresent(btn -> {
                    if (btn == ButtonType.YES) saveFile(model);
                    else if (btn == ButtonType.CANCEL) e.consume();
                });
            }
        });

        tab.setOnClosed(e -> {
            modelMap.remove(tab);
            ctx.getEventBus().publish(EditorEvent.FILE_CLOSED, model.getFilePath());
        });

        modelMap.put(tab, model);
        getTabs().add(tab);
        getSelectionModel().select(tab);

        // Trigger initial highlighting on FX thread after layout
        Platform.runLater(() -> {
            if (codeArea.getLength() > 0) {
                try {
                    codeArea.setStyleSpans(0,
                            UniversalSyntaxHighlighter.INSTANCE.computeHighlighting(codeArea.getText()));
                } catch (Exception ignored) {}
            }
        });
    }

    private CodeArea buildCodeArea(FileEditorModel model, Tab tab) {
        CodeArea codeArea = new CodeArea();
        codeArea.getStyleClass().add("code-area");
        codeArea.setParagraphGraphicFactory(LineNumberFactory.get(codeArea));

        // Suppress initial dirty-marking by loading text directly
        codeArea.replaceText(0, 0, model.getContent());
        codeArea.moveTo(0);

        // ── Async syntax highlighting ──────────────────────────────────────────
        codeArea.multiPlainChanges()
                .successionEnds(Duration.ofMillis(60))
                .subscribe(ignore -> {
                    String text = codeArea.getText();
                    try {
                        codeArea.setStyleSpans(0,
                                UniversalSyntaxHighlighter.INSTANCE.computeHighlighting(text));
                    } catch (Exception ex) {
                        LOG.warning("[EditorTabPane] Highlight error: " + ex.getMessage());
                    }
                });

        // ── Dirty tracking ─────────────────────────────────────────────────────
        codeArea.textProperty().addListener((obs, old, now) -> {
            model.setContent(now);
            tab.setText(model.getTabLabel());
            ctx.getEventBus().publish(EditorEvent.DIRTY_STATE_CHANGED, model.isDirty());
        });

        // ── Cursor tracking ────────────────────────────────────────────────────
        codeArea.currentParagraphProperty().addListener((obs, old, now) -> emitCursor(codeArea));
        codeArea.caretColumnProperty().addListener((obs, old, now) -> emitCursor(codeArea));

        // ── Anti-External Copy-Paste Protection ────────────────────────────────
        codeArea.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.isControlDown() && (event.getCode() == KeyCode.C || event.getCode() == KeyCode.X)) {
                String selected = codeArea.getSelectedText();
                if (selected != null && !selected.isEmpty()) {
                    ClipboardGuard.recordInternalCopy(selected);
                }
            } else if ((event.isControlDown() && event.getCode() == KeyCode.V)
                    || (event.isShiftDown() && event.getCode() == KeyCode.INSERT)) {
                Clipboard sysClip = Clipboard.getSystemClipboard();
                if (sysClip.hasString()) {
                    String text = sysClip.getString();
                    if (!ClipboardGuard.isPasteAllowed(text)) {
                        event.consume();
                        showPasteBlockedWarning();
                    }
                }
            }
        });

        // Context Menu with guarded copy/cut/paste
        ContextMenu cm = new ContextMenu();
        MenuItem cutItem = new MenuItem("Cut");
        cutItem.setOnAction(e -> {
            String sel = codeArea.getSelectedText();
            if (sel != null && !sel.isEmpty()) ClipboardGuard.recordInternalCopy(sel);
            codeArea.cut();
        });

        MenuItem copyItem = new MenuItem("Copy");
        copyItem.setOnAction(e -> {
            String sel = codeArea.getSelectedText();
            if (sel != null && !sel.isEmpty()) ClipboardGuard.recordInternalCopy(sel);
            codeArea.copy();
        });

        MenuItem pasteItem = new MenuItem("Paste");
        pasteItem.setOnAction(e -> {
            Clipboard sysClip = Clipboard.getSystemClipboard();
            if (sysClip.hasString()) {
                String text = sysClip.getString();
                if (!ClipboardGuard.isPasteAllowed(text)) {
                    showPasteBlockedWarning();
                    return;
                }
            }
            codeArea.paste();
        });

        MenuItem selectAllItem = new MenuItem("Select All");
        selectAllItem.setOnAction(e -> codeArea.selectAll());

        cm.getItems().addAll(cutItem, copyItem, pasteItem, new SeparatorMenuItem(), selectAllItem);
        codeArea.setContextMenu(cm);

        // Block external drag and drop of text into the code area
        codeArea.setOnDragOver(javafx.event.Event::consume);
        codeArea.setOnDragDropped(javafx.event.Event::consume);

        return codeArea;
    }

    private long lastWarningTime = 0;

    private void showPasteBlockedWarning() {
        long now = System.currentTimeMillis();
        if (now - lastWarningTime < 1500) return;
        lastWarningTime = now;
        Platform.runLater(() -> {
            Alert alert = new Alert(Alert.AlertType.WARNING);
            alert.setTitle("Security Restriction");
            alert.setHeaderText("External Paste Blocked");
            alert.setContentText("Pasting code from external applications (web browsers, external files, or AI tools) is blocked by security policy.\n\nYou can only copy and paste within LiteCode.");
            alert.show();
        });
    }

    // ── Private: save helper ──────────────────────────────────────────────────

    private void doSave(FileEditorModel model, Path target) throws IOException {
        String content = model.getContent();
        fs.writeFileAtomic(target, content);
        model.markSaved(target, content);

        // Update tab label
        Tab tab = findTab(model);
        if (tab != null) tab.setText(model.getTabLabel());

        ctx.getEventBus().publish(EditorEvent.FILE_SAVED, target);
        LOG.info("[EditorTabPane] Saved: " + target);
    }

    // ── Private utilities ─────────────────────────────────────────────────────

    private void emitCursor(CodeArea codeArea) {
        int line = codeArea.getCurrentParagraph() + 1;
        int col  = codeArea.getCaretColumn() + 1;
        ctx.getEventBus().publish(EditorEvent.CURSOR_MOVED, new int[]{line, col});
    }

    private Tab findTab(FileEditorModel model) {
        return modelMap.entrySet().stream()
                .filter(e -> e.getValue() == model)
                .map(Map.Entry::getKey)
                .findFirst().orElse(null);
    }

    private void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message, ButtonType.OK);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.show();
    }
}
