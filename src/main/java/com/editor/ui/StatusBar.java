package com.editor.ui;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.util.Duration;

public class StatusBar extends HBox {

    private final Label leftLabel;
    private final Label positionLabel;
    private final Label encodingLabel;
    private final Label languageLabel;
    private final Label memoryLabel;

    public StatusBar() {
        setAlignment(Pos.CENTER_LEFT);
        setSpacing(12);
        getStyleClass().add("status-bar");
        setMinHeight(24);
        setPrefHeight(24);

        leftLabel = new Label("LiteCode (JavaFX)  |  No-AI Mode: ACTIVE");
        HBox.setHgrow(leftLabel, Priority.ALWAYS);

        positionLabel = new Label("Ln 1, Col 1");
        encodingLabel = new Label("UTF-8");
        languageLabel = new Label("Plain Text");
        memoryLabel = new Label("RAM: -- MB");

        getChildren().addAll(leftLabel, positionLabel, encodingLabel, languageLabel, memoryLabel);

        // Memory tracker update timer (every 1.5 seconds)
        Timeline memoryTimeline = new Timeline(new KeyFrame(Duration.seconds(1.5), e -> updateMemory()));
        memoryTimeline.setCycleCount(Animation.INDEFINITE);
        memoryTimeline.play();

        updateMemory();
    }

    public void setCursorPosition(int line, int col) {
        positionLabel.setText("Ln " + line + ", Col " + col);
    }

    public void setLanguage(String lang) {
        languageLabel.setText(lang);
    }

    private void updateMemory() {
        Runtime rt = Runtime.getRuntime();
        long usedBytes = rt.totalMemory() - rt.freeMemory();
        double usedMB = usedBytes / (1024.0 * 1024.0);
        memoryLabel.setText(String.format("RAM: %.1f MB", usedMB));
    }
}
