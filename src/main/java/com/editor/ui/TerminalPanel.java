package com.editor.ui;

import com.editor.exec.LanguageCommandMap;
import com.editor.exec.ProcessRunner;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.io.File;
import java.nio.file.Path;

public class TerminalPanel extends VBox {

    private final ProcessRunner processRunner;
    private final LanguageCommandMap languageCommandMap;
    private final EditorTabPane editorTabPane;

    private final TextArea outputArea;
    private final Button runBtn;
    private final Button stopBtn;
    private final TextField customCmdInput;
    private final CheckBox autoScrollCheck;
    private final Label statusLabel;

    public TerminalPanel(ProcessRunner processRunner, LanguageCommandMap languageCommandMap, EditorTabPane editorTabPane) {
        this.processRunner = processRunner;
        this.languageCommandMap = languageCommandMap;
        this.editorTabPane = editorTabPane;

        setSpacing(0);
        getStyleClass().add("terminal-panel");

        // Terminal output area
        outputArea = new TextArea();
        outputArea.getStyleClass().addAll("terminal-output", "code-editor");
        outputArea.setEditable(false);
        outputArea.setWrapText(false);
        VBox.setVgrow(outputArea, Priority.ALWAYS);

        // Header controls
        HBox header = new HBox(8);
        header.setAlignment(Pos.CENTER_LEFT);
        header.getStyleClass().add("terminal-header");

        runBtn = new Button("▶ Run");
        runBtn.getStyleClass().add("btn-run");
        runBtn.setOnAction(e -> runActiveFile());

        stopBtn = new Button("■ Stop");
        stopBtn.getStyleClass().add("btn-stop");
        stopBtn.setDisable(true);
        stopBtn.setOnAction(e -> stopExecution());

        Button clearBtn = new Button("Clear");
        clearBtn.getStyleClass().add("btn-secondary");
        clearBtn.setOnAction(e -> outputArea.clear());

        autoScrollCheck = new CheckBox("Auto-scroll");
        autoScrollCheck.setSelected(true);
        autoScrollCheck.setStyle("-fx-text-fill: #969696; -fx-font-size: 11.5px;");

        statusLabel = new Label("Idle");
        statusLabel.setStyle("-fx-text-fill: #969696; -fx-font-size: 11.5px;");

        customCmdInput = new TextField();
        customCmdInput.setPromptText("Run arbitrary command (e.g. git status, python test.py)...");
        customCmdInput.setStyle("-fx-background-color: #2b2b2b; -fx-text-fill: #ffffff; -fx-font-family: Consolas;");
        HBox.setHgrow(customCmdInput, Priority.ALWAYS);

        Button executeCustomBtn = new Button("Execute");
        executeCustomBtn.getStyleClass().add("btn-secondary");
        executeCustomBtn.setOnAction(e -> executeCustomCommand());
        customCmdInput.setOnAction(e -> executeCustomCommand());

        header.getChildren().addAll(runBtn, stopBtn, clearBtn, autoScrollCheck, statusLabel, customCmdInput, executeCustomBtn);

        getChildren().addAll(header, outputArea);

        // Hook output consumer from ProcessRunner
        processRunner.setOutputConsumer(this::appendOutputLine);
    }

    public void runActiveFile() {
        Path activePath = editorTabPane.getActiveFilePath();
        if (activePath == null) {
            outputArea.appendText("[Error] No file is currently open or active.\n");
            return;
        }

        // Save active file first
        editorTabPane.saveActiveFile();

        File file = activePath.toFile();
        String command = languageCommandMap.resolveCommand(file);
        if (command == null) {
            outputArea.appendText("[Error] No execution runner configured for: " + file.getName() + "\n");
            return;
        }

        runBtn.setDisable(true);
        stopBtn.setDisable(false);
        statusLabel.setText("Running: " + file.getName());
        statusLabel.setStyle("-fx-text-fill: #38bdf8; -fx-font-size: 11.5px;");

        processRunner.runCommand(command, file.getParentFile());
    }

    public void stopExecution() {
        processRunner.stop();
    }

    private void executeCustomCommand() {
        String cmd = customCmdInput.getText().trim();
        if (cmd.isEmpty()) return;

        Path activePath = editorTabPane.getActiveFilePath();
        File workDir = activePath != null ? activePath.toFile().getParentFile() : new File(".");

        runBtn.setDisable(true);
        stopBtn.setDisable(false);
        statusLabel.setText("Executing CLI...");
        statusLabel.setStyle("-fx-text-fill: #38bdf8; -fx-font-size: 11.5px;");

        processRunner.runCommand(cmd, workDir);
        customCmdInput.clear();
    }

    private void appendOutputLine(ProcessRunner.LineType type, String line) {
        String prefix = "";
        switch (type) {
            case COMMAND:
                prefix = "";
                break;
            case STDERR:
                prefix = "[ERR] ";
                break;
            case SYSTEM_INFO:
                prefix = "";
                runBtn.setDisable(false);
                stopBtn.setDisable(true);
                statusLabel.setText("Idle");
                statusLabel.setStyle("-fx-text-fill: #969696; -fx-font-size: 11.5px;");
                break;
            case STDOUT:
            default:
                prefix = "";
                break;
        }

        outputArea.appendText(prefix + line + "\n");

        if (autoScrollCheck.isSelected()) {
            outputArea.setScrollTop(Double.MAX_VALUE);
        }
    }
}
