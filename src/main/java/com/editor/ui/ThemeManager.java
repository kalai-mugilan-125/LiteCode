package com.editor.ui;

import javafx.scene.Scene;

import java.net.URL;
import java.util.logging.Logger;
import java.util.prefs.Preferences;

/**
 * Manages active application theme (Light and Dark) and stylesheet application.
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

    private static final Preferences PREFS = Preferences.userNodeForPackage(ThemeManager.class);
    private static final String PREF_KEY = "active_theme";

    private static Theme currentTheme = Theme.DARK;

    static {
        String saved = PREFS.get(PREF_KEY, Theme.DARK.name());
        try {
            currentTheme = Theme.valueOf(saved);
        } catch (Exception e) {
            currentTheme = Theme.DARK;
        }
    }

    private ThemeManager() {}

    public static Theme getCurrentTheme() {
        return currentTheme;
    }

    public static boolean isDark() {
        return currentTheme == Theme.DARK;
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
    }

    public static Theme toggleTheme(Scene scene) {
        Theme next = (currentTheme == Theme.DARK) ? Theme.LIGHT : Theme.DARK;
        applyTheme(scene, next);
        return next;
    }
}
