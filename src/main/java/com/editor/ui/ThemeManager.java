package com.editor.ui;

import javafx.scene.Scene;

import java.net.URL;
import java.util.logging.Logger;
import java.util.prefs.Preferences;

/**
 * Manages active application theme (Light and Dark) and syntax highlighting style (Colored vs Bold Monochrome).
 */
public final class ThemeManager {

    private static final Logger LOG = Logger.getLogger(ThemeManager.class.getName());

    public enum Theme {
        DARK("🌙 Dark Mode", "/css/dark-theme.css"),
        LIGHT("☀️ Light Mode", "/css/light-theme.css");

        private final String displayName;
        private final String cssPath;

        Theme(String displayName, String cssPath) {
            this.displayName = displayName;
            this.cssPath = cssPath;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getCssPath() {
            return cssPath;
        }
    }

    public enum HighlightingMode {
        COLORED("Colored"),
        BOLD("Bold Monochrome");

        private final String displayName;

        HighlightingMode(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    private static final Preferences PREFS = Preferences.userNodeForPackage(ThemeManager.class);
    private static final String PREF_KEY = "active_theme";
    private static final String PREF_HIGHLIGHT_MODE = "highlighting_mode";

    private static Theme currentTheme = Theme.DARK;
    private static HighlightingMode currentHighlightingMode = HighlightingMode.COLORED;

    static {
        String savedTheme = PREFS.get(PREF_KEY, Theme.DARK.name());
        try {
            currentTheme = Theme.valueOf(savedTheme);
        } catch (Exception e) {
            currentTheme = Theme.DARK;
        }

        String savedMode = PREFS.get(PREF_HIGHLIGHT_MODE, HighlightingMode.COLORED.name());
        try {
            currentHighlightingMode = HighlightingMode.valueOf(savedMode);
        } catch (Exception e) {
            currentHighlightingMode = HighlightingMode.COLORED;
        }
    }

    private ThemeManager() {}

    public static Theme getCurrentTheme() {
        return currentTheme;
    }

    public static boolean isDark() {
        return currentTheme == Theme.DARK;
    }

    public static HighlightingMode getHighlightingMode() {
        return currentHighlightingMode;
    }

    public static void applyTheme(Scene scene, Theme theme) {
        if (scene == null || theme == null) return;
        currentTheme = theme;
        PREFS.put(PREF_KEY, theme.name());

        scene.getStylesheets().clear();
        URL cssUrl = ThemeManager.class.getResource(theme.getCssPath());
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
            LOG.info("[ThemeManager] Applied theme: " + theme.getDisplayName());
        } else {
            LOG.warning("[ThemeManager] CSS stylesheet not found: " + theme.getCssPath());
        }

        // Reapply highlighting mode class to root node
        setHighlightingMode(scene, currentHighlightingMode);
    }

    public static Theme toggleTheme(Scene scene) {
        Theme next = (currentTheme == Theme.DARK) ? Theme.LIGHT : Theme.DARK;
        applyTheme(scene, next);
        return next;
    }

    public static void setHighlightingMode(Scene scene, HighlightingMode mode) {
        if (mode == null) return;
        currentHighlightingMode = mode;
        PREFS.put(PREF_HIGHLIGHT_MODE, mode.name());

        if (scene != null && scene.getRoot() != null) {
            if (mode == HighlightingMode.BOLD) {
                if (!scene.getRoot().getStyleClass().contains("mode-bold")) {
                    scene.getRoot().getStyleClass().add("mode-bold");
                }
            } else {
                scene.getRoot().getStyleClass().remove("mode-bold");
            }
        }
        LOG.info("[ThemeManager] Set highlighting mode to: " + mode.getDisplayName());
    }
}
