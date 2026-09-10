package com.editor.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class EditorTabPane extends TabPane {

    public static class FileEditor {
        public Path path;
        public String title;
        public TextArea textArea;
        public TextArea lineNumbers;
        public boolean isDirty;
        public String originalContent;
        public Tab tab;

        public FileEditor(Path path, String title) {
            this.path = path;
            this.title = title;
            this.isDirty = false;
        }
    }

    private final Map<Tab, FileEditor> editorMap = new HashMap<>();
    private int untitledCount = 1;
    private BiConsumer<Integer, Integer> cursorListener;
    private Consumer<Path> activeFileListener;

    public EditorTabPane() {
        setTabClosingPolicy(TabClosingPolicy.ALL_TABS);

        getSelectionModel().selectedItemProperty().addListener((obs, oldTab, newTab) -> {
            if (newTab != null && editorMap.containsKey(newTab)) {
                FileEditor fe = editorMap.get(newTab);
                if (activeFileListener != null) {
                    activeFileListener.accept(fe.path);
                }
                updateCursorPos(fe.textArea);
            } else if (activeFileListener != null) {
                activeFileListener.accept(null);
            }
        });
    }

    public void setCursorListener(BiConsumer<Integer, Integer> listener) {
        this.cursorListener = listener;
    }

    public void setActiveFileListener(Consumer<Path> listener) {
        this.activeFileListener = listener;
    }

    public void openFile(Path path) {
        Path canonical = path.toAbsolutePath().normalize();

        // Check if already open
        for (Map.Entry<Tab, FileEditor> entry : editorMap.entrySet()) {
            if (canonical.equals(entry.getValue().path)) {
                getSelectionModel().select(entry.getKey());
                return;
            }
        }

        try {
            String content = Files.readString(canonical, StandardCharsets.UTF_8);
            FileEditor fe = new FileEditor(canonical, canonical.getFileName().toString());
            fe.originalContent = content;

            Tab tab = createTab(fe, content);
            editorMap.put(tab, fe);
            getTabs().add(tab);
            getSelectionModel().select(tab);
        } catch (IOException e) {
            Alert alert = new Alert(Alert.AlertType.ERROR, "Failed to read file: " + e.getMessage());
            alert.show();
        }
    }

    public void newFile() {
        String title = "Untitled-" + (untitledCount++);
        FileEditor fe = new FileEditor(null, title);
        fe.originalContent = "";

        Tab tab = createTab(fe, "");
        editorMap.put(tab, fe);
        getTabs().add(tab);
        getSelectionModel().select(tab);
    }

    private Tab createTab(FileEditor fe, String initialText) {
        Tab tab = new Tab(fe.title);
        fe.tab = tab;

        // Line numbers gutter
        TextArea lineGutter = new TextArea();
        lineGutter.getStyleClass().addAll("line-numbers");
        lineGutter.setEditable(false);
        lineGutter.setFocusTraversable(false);
        lineGutter.setPrefWidth(50);
        lineGutter.setMinWidth(45);
        lineGutter.setMaxWidth(80);

        // Code area
        TextArea codeArea = new TextArea(initialText);
        codeArea.getStyleClass().add("code-editor");
        codeArea.setWrapText(false);
        HBox.setHgrow(codeArea, Priority.ALWAYS);

        fe.textArea = codeArea;
        fe.lineNumbers = lineGutter;

        // Update line numbers on text change
        updateLineNumbers(lineGutter, initialText);

        codeArea.textProperty().addListener((obs, oldVal, newVal) -> {
            updateLineNumbers(lineGutter, newVal);
            if (!fe.isDirty && !newVal.equals(fe.originalContent)) {
                fe.isDirty = true;
                tab.setText(fe.title + " *");
            } else if (fe.isDirty && newVal.equals(fe.originalContent)) {
                fe.isDirty = false;
                tab.setText(fe.title);
            }
        });

        // Sync scrolling
        codeArea.scrollTopProperty().addListener((obs, oldVal, newVal) -> {
            lineGutter.setScrollTop(newVal.doubleValue());
        });

        // Cursor line & col listener
        codeArea.caretPositionProperty().addListener((obs, oldVal, newVal) -> {
            updateCursorPos(codeArea);
        });

        HBox editorBox = new HBox(0, lineGutter, codeArea);
        VBox.setVgrow(editorBox, Priority.ALWAYS);
        tab.setContent(editorBox);

        tab.setOnCloseRequest(e -> {
            if (fe.isDirty) {
                Alert alert = new Alert(Alert.AlertType.CONFIRMATION,
                        "Save changes to " + fe.title + " before closing?",
                        ButtonType.YES, ButtonType.NO, ButtonType.CANCEL);
                alert.setTitle("Unsaved Changes");
                alert.setHeaderText(null);
                alert.showAndWait().ifPresent(res -> {
                    if (res == ButtonType.YES) {
                        saveFile(fe);
                    } else if (res == ButtonType.CANCEL) {
                        e.consume();
                    }
                });
            }
        });

        tab.setOnClosed(e -> editorMap.remove(tab));

        return tab;
    }

    private void updateLineNumbers(TextArea gutter, String text) {
        int lines = 1;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') lines++;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i <= lines; i++) {
            sb.append(i).append("\n");
        }
        gutter.setText(sb.toString());
    }

    private void updateCursorPos(TextArea textArea) {
        if (cursorListener == null || textArea == null) return;
        int caret = textArea.getCaretPosition();
        String text = textArea.getText();

        int line = 1;
        int col = 1;
        int lastNewLine = -1;

        for (int i = 0; i < caret && i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                line++;
                lastNewLine = i;
            }
        }
        col = caret - lastNewLine;
        cursorListener.accept(line, col);
    }

    public boolean saveActiveFile() {
        Tab activeTab = getSelectionModel().getSelectedItem();
        if (activeTab != null && editorMap.containsKey(activeTab)) {
            return saveFile(editorMap.get(activeTab));
        }
        return false;
    }

    public boolean saveFile(FileEditor fe) {
        if (fe == null) return false;

        if (fe.path == null) {
            // Untitled file - ask for path
            TextInputDialog dialog = new TextInputDialog("Main.java");
            dialog.setTitle("Save File");
            dialog.setHeaderText("Specify file name to save in current directory");
            dialog.setContentText("Filename:");
            var res = dialog.showAndWait();
            if (res.isPresent() && !res.get().trim().isEmpty()) {
                fe.path = Path.of(res.get().trim()).toAbsolutePath().normalize();
                fe.title = fe.path.getFileName().toString();
            } else {
                return false;
            }
        }

        try {
            String content = fe.textArea.getText();
            Files.writeString(fe.path, content, StandardCharsets.UTF_8);
            fe.originalContent = content;
            fe.isDirty = false;
            fe.tab.setText(fe.title);
            return true;
        } catch (IOException e) {
            Alert alert = new Alert(Alert.AlertType.ERROR, "Failed to save file: " + e.getMessage());
            alert.show();
            return false;
        }
    }

    public Path getActiveFilePath() {
        Tab activeTab = getSelectionModel().getSelectedItem();
        if (activeTab != null && editorMap.containsKey(activeTab)) {
            return editorMap.get(activeTab).path;
        }
        return null;
    }
}
