package com.editor;

import com.editor.ui.MainLayout;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

public class App extends Application {

    private MainLayout mainLayout;

    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle("LiteCode - JavaFX Lightweight Editor (Strict No-AI)");

        mainLayout = new MainLayout(primaryStage);
        Scene scene = new Scene(mainLayout, 1340, 820);

        // Load custom VS Code dark theme
        var cssUrl = getClass().getResource("/css/dark-theme.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }

        primaryStage.setScene(scene);
        primaryStage.setMinWidth(960);
        primaryStage.setMinHeight(600);

        // Ensure child processes are cleanly killed on window close
        primaryStage.setOnCloseRequest(e -> {
            if (mainLayout != null) {
                mainLayout.shutdown();
            }
        });

        primaryStage.show();
    }

    @Override
    public void stop() {
        if (mainLayout != null) {
            mainLayout.shutdown();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
