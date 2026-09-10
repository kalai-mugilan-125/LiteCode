package com.editor;

import com.editor.core.EditorContext;
import com.editor.ui.MainLayout;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.nio.file.Path;
import java.util.logging.Logger;

/**
 * JavaFX application entry point for LiteCode.
 *
 * <p>Initialization order:
 * <ol>
 *   <li>Determine workspace root (working directory at launch)</li>
 *   <li>Initialize {@link EditorContext} singleton (wires all services)</li>
 *   <li>Create {@link MainLayout} (reads from EditorContext)</li>
 *   <li>Load the dark theme CSS</li>
 *   <li>Show the primary window</li>
 * </ol>
 */
public final class App extends Application {

    private static final Logger LOG = Logger.getLogger(App.class.getName());

    private MainLayout mainLayout;

    @Override
    public void start(Stage primaryStage) {
        // ── 1. Initialize EditorContext with workspace root ────────────────────
        Path workspaceRoot = Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize();
        EditorContext.initialize(workspaceRoot);
        LOG.info("[App] Starting LiteCode. Workspace: " + workspaceRoot);

        // ── 2. Build UI ───────────────────────────────────────────────────────
        mainLayout = new MainLayout(primaryStage, EditorContext.getInstance());

        // ── 3. Create scene + load CSS ────────────────────────────────────────
        Scene scene = new Scene(mainLayout, 1360, 840);
        var cssUrl = getClass().getResource("/css/dark-theme.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
            LOG.info("[App] Dark theme CSS loaded.");
        } else {
            LOG.warning("[App] dark-theme.css not found on classpath!");
        }

        // ── 4. Configure stage ────────────────────────────────────────────────
        primaryStage.setTitle("LiteCode — Lightweight Code Editor (No-AI)");
        primaryStage.setScene(scene);
        primaryStage.setMinWidth(960);
        primaryStage.setMinHeight(600);

        // Graceful shutdown: kill child processes on window close
        primaryStage.setOnCloseRequest(e -> {
            if (mainLayout != null) mainLayout.shutdown();
        });

        primaryStage.show();
    }

    @Override
    public void stop() {
        if (mainLayout != null) mainLayout.shutdown();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
