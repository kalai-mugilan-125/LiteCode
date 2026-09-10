package com.editor.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * VS Code-style Entry Point / Welcome View displayed when launching LiteCode.
 */
public final class WelcomeView extends VBox {

    public WelcomeView(Runnable onOpenFile, Runnable onOpenFolder, Runnable onNewFile) {
        setSpacing(28);
        setPadding(new Insets(40, 50, 40, 50));
        setAlignment(Pos.TOP_CENTER);
        getStyleClass().add("welcome-view");

        // ── Header Section ───────────────────────────────────────────────────
        Label titleLabel = new Label("LiteCode");
        titleLabel.getStyleClass().add("welcome-title");

        Label subtitleLabel = new Label("Lightweight, Fast & Modular Code Editor");
        subtitleLabel.getStyleClass().add("welcome-subtitle");

        VBox headerBox = new VBox(6, titleLabel, subtitleLabel);
        headerBox.setAlignment(Pos.CENTER);

        // ── Main Content Grid (Start Cards vs Shortcuts) ───────────────────────
        HBox mainContent = new HBox(50);
        mainContent.setAlignment(Pos.TOP_CENTER);
        mainContent.setMaxWidth(860);

        // Left Column: Start Actions
        VBox startColumn = new VBox(14);
        startColumn.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(startColumn, Priority.ALWAYS);

        Label startHeading = new Label("Start");
        startHeading.getStyleClass().add("welcome-section-heading");

        Button newFileBtn = createActionButton("📄  New File", "Create a new untitled file", "Ctrl + N", onNewFile);
        Button openFileBtn = createActionButton("📂  Open File...", "Open an existing file from any directory", "Ctrl + O", onOpenFile);
        Button openFolderBtn = createActionButton("📁  Open Folder...", "Open a project workspace directory", "Ctrl + K, Ctrl + O", onOpenFolder);

        startColumn.getChildren().addAll(startHeading, newFileBtn, openFileBtn, openFolderBtn);

        // Right Column: Helpful Shortcuts / Cheat Sheet
        VBox shortcutsColumn = new VBox(14);
        shortcutsColumn.setAlignment(Pos.TOP_LEFT);
        HBox.setHgrow(shortcutsColumn, Priority.ALWAYS);

        Label shortcutsHeading = new Label("Quick Reference");
        shortcutsHeading.getStyleClass().add("welcome-section-heading");

        GridPane grid = new GridPane();
        grid.setHgap(20);
        grid.setVgap(10);

        addShortcutRow(grid, 0, "Run Active File", "F5");
        addShortcutRow(grid, 1, "Stop Running File", "Shift + F5");
        addShortcutRow(grid, 2, "Toggle Theme", "Ctrl + T");
        addShortcutRow(grid, 3, "Close Active Tab", "Ctrl + W");
        addShortcutRow(grid, 4, "Open File Picker", "Ctrl + O");
        addShortcutRow(grid, 5, "Open Folder Picker", "Ctrl + K, Ctrl + O");

        shortcutsColumn.getChildren().addAll(shortcutsHeading, grid);

        mainContent.getChildren().addAll(startColumn, shortcutsColumn);

        getChildren().addAll(headerBox, mainContent);
    }

    private Button createActionButton(String text, String description, String shortcut, Runnable action) {
        VBox box = new VBox(3);
        Label title = new Label(text);
        title.getStyleClass().add("welcome-action-title");

        Label desc = new Label(description + (shortcut != null ? " (" + shortcut + ")" : ""));
        desc.getStyleClass().add("welcome-action-desc");

        box.getChildren().addAll(title, desc);

        Button btn = new Button();
        btn.setGraphic(box);
        btn.getStyleClass().add("welcome-action-button");
        btn.setMaxWidth(Double.MAX_VALUE);
        btn.setAlignment(Pos.CENTER_LEFT);
        btn.setOnAction(e -> {
            if (action != null) action.run();
        });

        return btn;
    }

    private void addShortcutRow(GridPane grid, int row, String labelText, String shortcutText) {
        Label label = new Label(labelText);
        label.getStyleClass().add("welcome-shortcut-label");

        Label badge = new Label(shortcutText);
        badge.getStyleClass().add("welcome-shortcut-badge");

        grid.add(label, 0, row);
        grid.add(badge, 1, row);
    }
}
