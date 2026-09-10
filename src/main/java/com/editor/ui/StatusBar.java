package com.editor.ui;

import com.editor.core.EditorContext;
import com.editor.core.EditorEvent;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.util.Duration;

/**
 * Bottom status bar that observes {@link EditorEvent} changes via the {@link com.editor.core.EventBus}.
 *
 * <h3>Displays:</h3>
 * <ul>
 *   <li>Cursor position (line:column)</li>
 *   <li>Active language name</li>
 *   <li>Dirty (unsaved) indicator</li>
 *   <li>Application branding</li>
 * </ul>
 */
public final class StatusBar extends HBox {

    private final Label cursorLabel;
    private final Label languageLabel;
    private final Label dirtyLabel;
    private final Label ramLabel;

    public StatusBar(EditorContext ctx) {
        setAlignment(Pos.CENTER_LEFT);
        setPadding(new Insets(2, 10, 2, 10));
        setSpacing(16);
        getStyleClass().add("status-bar");

        // Left side: app name + dirty indicator
        Label appLabel = new Label("LiteCode");
        appLabel.getStyleClass().add("status-app-label");

        dirtyLabel = new Label("");
        dirtyLabel.getStyleClass().add("status-dirty-label");

        HBox leftBox = new HBox(8, appLabel, dirtyLabel);
        leftBox.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(leftBox, Priority.ALWAYS);

        // Right side: security badge + theme toggle + RAM usage + language + cursor
        Label securityBadge = new Label("🛡️ Anti-Paste Active");
        securityBadge.getStyleClass().add("status-security-label");

        Button themeBtn = new Button(ThemeManager.getCurrentTheme().getDisplayName());
        themeBtn.getStyleClass().add("status-theme-toggle");
        themeBtn.setOnAction(e -> {
            ThemeManager.Theme next = ThemeManager.toggleTheme(getScene());
            themeBtn.setText(next.getDisplayName());
        });

        ramLabel = new Label();
        ramLabel.getStyleClass().add("status-ram-label");
        updateRamUsage(ramLabel);

        Timeline ramTimeline = new Timeline(
                new KeyFrame(Duration.seconds(2), e -> updateRamUsage(ramLabel))
        );
        ramTimeline.setCycleCount(Timeline.INDEFINITE);
        ramTimeline.play();

        languageLabel = new Label("Plain Text");
        languageLabel.getStyleClass().add("status-language-label");

        cursorLabel = new Label("Ln 1, Col 1");
        cursorLabel.getStyleClass().add("status-cursor-label");

        HBox rightBox = new HBox(12, securityBadge, themeBtn, ramLabel, languageLabel, cursorLabel);
        rightBox.setAlignment(Pos.CENTER_RIGHT);

        getChildren().addAll(leftBox, rightBox);

        // ── EventBus subscriptions ────────────────────────────────────────────
        ctx.getEventBus().subscribe(EditorEvent.CURSOR_MOVED, (int[] pos) -> {
            cursorLabel.setText("Ln " + pos[0] + ", Col " + pos[1]);
        });

        ctx.getEventBus().subscribe(EditorEvent.LANGUAGE_CHANGED, (String lang) -> {
            languageLabel.setText(lang != null ? lang : "Plain Text");
        });

        ctx.getEventBus().subscribe(EditorEvent.DIRTY_STATE_CHANGED, (Boolean dirty) -> {
            dirtyLabel.setText(Boolean.TRUE.equals(dirty) ? "●" : "");
            dirtyLabel.setStyle(Boolean.TRUE.equals(dirty)
                    ? "-fx-text-fill: #fbbf24;" : "");
        });
    }

    private void updateRamUsage(Label label) {
        Runtime rt = Runtime.getRuntime();
        long usedMb = (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024);
        long totalMb = rt.totalMemory() / (1024 * 1024);
        label.setText("💾 RAM: " + usedMb + " / " + totalMb + " MB");
    }
}

