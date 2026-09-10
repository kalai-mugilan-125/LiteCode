package com.editor.ui;

import com.editor.exec.LanguageCommandMap;
import com.editor.exec.ProcessRunner;
import javafx.application.Platform;
import javafx.geometry.Orientation;
import javafx.scene.control.*;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.BorderPane;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;

import java.io.File;
import java.nio.file.Path;

public class MainLayout extends BorderPane {

    private final Stage stage;
    private final ProcessRunner processRunner;
    private final LanguageCommandMap languageCommandMap;
    private final EditorTabPane editorTabPane;
    private final FileTreePanel fileTreePanel;
    private final TerminalPanel terminalPanel;
    private final StatusBar statusBar;

    public MainLayout(Stage stage) {
        this.stage = stage;
        this.processRunner = new ProcessRunner();
        this.languageCommandMap = new LanguageCommandMap();

        this.editorTabPane = new EditorTabPane();
        this.fileTreePanel = new FileTreePanel(Path.of("."), editorTabPane);
        this.terminalPanel = new TerminalPanel(processRunner, languageCommandMap, editorTabPane);
        this.statusBar = new StatusBar();

        // Connect status bar callbacks
        editorTabPane.setCursorListener(statusBar::setCursorPosition);
        editorTabPane.setActiveFileListener(path -> {
            if (path != null) {
                statusBar.setLanguage(languageCommandMap.getLanguageName(path.toFile()));
            } else {
                statusBar.setLanguage("Plain Text");
            }
        });

        // Setup layouts
        setTop(createMenuBar());

        // Split editor & terminal vertically
        SplitPane centerSplit = new SplitPane();
        centerSplit.setOrientation(Orientation.VERTICAL);
        centerSplit.getItems().addAll(editorTabPane, terminalPanel);
        centerSplit.setDividerPositions(0.68);

        // Split explorer & center horizontally
        SplitPane mainSplit = new SplitPane();
        mainSplit.setOrientation(Orientation.HORIZONTAL);
        mainSplit.getItems().addAll(fileTreePanel, centerSplit);
        mainSplit.setDividerPositions(0.22);

        setCenter(mainSplit);
        setBottom(statusBar);

        // Register global key accelerators
        setupKeyShortcuts();

        // Open an initial file
        editorTabPane.newFile();
    }

    private MenuBar createMenuBar() {
        MenuBar menuBar = new MenuBar();

        // File Menu
        Menu fileMenu = new Menu("File");
        MenuItem newFileItem = new MenuItem("New File");
        newFileItem.setAccelerator(new KeyCodeCombination(KeyCode.N, KeyCombination.CONTROL_DOWN));
        newFileItem.setOnAction(e -> editorTabPane.newFile());

        MenuItem openFolderItem = new MenuItem("Open Workspace Folder...");
        openFolderItem.setOnAction(e -> {
            DirectoryChooser dc = new DirectoryChooser();
            dc.setTitle("Select Workspace Folder");
            File dir = dc.showDialog(stage);
            if (dir != null) {
                fileTreePanel.setRootPath(dir.toPath());
            }
        });

        MenuItem saveItem = new MenuItem("Save");
        saveItem.setAccelerator(new KeyCodeCombination(KeyCode.S, KeyCombination.CONTROL_DOWN));
        saveItem.setOnAction(e -> editorTabPane.saveActiveFile());

        MenuItem exitItem = new MenuItem("Exit");
        exitItem.setOnAction(e -> {
            shutdown();
            Platform.exit();
        });

        fileMenu.getItems().addAll(newFileItem, openFolderItem, saveItem, new SeparatorMenuItem(), exitItem);

        // Run Menu
        Menu runMenu = new Menu("Run");
        MenuItem runItem = new MenuItem("Run Active File");
        runItem.setAccelerator(new KeyCodeCombination(KeyCode.F5));
        runItem.setOnAction(e -> terminalPanel.runActiveFile());

        MenuItem stopItem = new MenuItem("Stop Execution");
        stopItem.setAccelerator(new KeyCodeCombination(KeyCode.F5, KeyCombination.SHIFT_DOWN));
        stopItem.setOnAction(e -> terminalPanel.stopExecution());

        runMenu.getItems().addAll(runItem, stopItem);

        // Help Menu
        Menu helpMenu = new Menu("Help");
        MenuItem aboutItem = new MenuItem("About LiteCode");
        aboutItem.setOnAction(e -> showAboutDialog());
        helpMenu.getItems().add(aboutItem);

        menuBar.getMenus().addAll(fileMenu, runMenu, helpMenu);
        return menuBar;
    }

    private void setupKeyShortcuts() {
        addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.F5) {
                if (event.isShiftDown()) {
                    terminalPanel.stopExecution();
                } else {
                    terminalPanel.runActiveFile();
                }
                event.consume();
            }
        });
    }

    private void showAboutDialog() {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle("About LiteCode (JavaFX)");
        alert.setHeaderText("LiteCode JavaFX Code Editor");
        alert.setContentText("A lightweight, cross-platform code editor with:\n" +
                "• Strict Zero-AI architecture (no background LLMs or telemetry)\n" +
                "• Complete CLI-based execution & streaming output\n" +
                "• Low memory target (~100-180 MB active JVM)\n" +
                "• Workspace folder navigation & multi-tab editing\n" +
                "• Configurable execution via languages.json");
        alert.showAndWait();
    }

    public void shutdown() {
        if (processRunner != null) {
            processRunner.stop();
        }
    }
}
