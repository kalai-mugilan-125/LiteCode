package com.editor.security;

import java.util.Objects;
import java.util.logging.Logger;
import java.util.prefs.Preferences;

/**
 * Security guard that prevents copying and pasting code from external sources.
 *
 * <p>When external paste protection is active:
 * Only text copied internally within LiteCode (via Ctrl+C, Ctrl+X, or context menu) is permitted to be pasted.
 * Any external text originating from web browsers, external editors, chat applications, or AI tools is blocked.
 */
public final class ClipboardGuard {

    private static final Logger LOG = Logger.getLogger(ClipboardGuard.class.getName());
    private static final Preferences PREFS = Preferences.userNodeForPackage(ClipboardGuard.class);
    private static final String PREF_BLOCK_EXTERNAL = "block_external_paste";

    private static volatile boolean blockExternalPaste = PREFS.getBoolean(PREF_BLOCK_EXTERNAL, true);

    /** Stores the exact content of text copied internally within LiteCode. */
    private static volatile String lastInternalCopiedText = null;

    private ClipboardGuard() {}

    public static boolean isBlockExternalPasteEnabled() {
        return blockExternalPaste;
    }

    public static void setBlockExternalPasteEnabled(boolean enabled) {
        blockExternalPaste = enabled;
        PREFS.putBoolean(PREF_BLOCK_EXTERNAL, enabled);
        LOG.info("[ClipboardGuard] Block external paste set to: " + enabled);
    }

    /**
     * Records text that was copied or cut internally within LiteCode.
     *
     * @param text the text copied to clipboard
     */
    public static void recordInternalCopy(String text) {
        if (text != null) {
            lastInternalCopiedText = text;
        }
    }

    /**
     * Checks whether pasting the current clipboard content is allowed.
     *
     * @param clipboardText text currently in the system clipboard
     * @return {@code true} if paste is allowed, {@code false} if external and blocked
     */
    public static boolean isPasteAllowed(String clipboardText) {
        if (!blockExternalPaste) {
            return true;
        }
        if (clipboardText == null || clipboardText.isEmpty()) {
            return true;
        }
        return Objects.equals(lastInternalCopiedText, clipboardText);
    }
}
