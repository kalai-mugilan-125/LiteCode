package com.editor.core;

/**
 * All typed events published on the {@link EventBus}.
 *
 * <p>Each constant carries a generic type hint via its {@link #payloadType} field
 * so consumers can cast safely.
 */
public enum EditorEvent {

    // ── File lifecycle ────────────────────────────────────────────────────────
    /** Payload: {@link java.nio.file.Path} of the opened file. */
    FILE_OPENED(java.nio.file.Path.class),

    /** Payload: {@link java.nio.file.Path} of the saved file. */
    FILE_SAVED(java.nio.file.Path.class),

    /** Payload: {@link java.nio.file.Path} of the closed file (or {@code null} for untitled). */
    FILE_CLOSED(java.nio.file.Path.class),

    /** Payload: {@link java.nio.file.Path} of the file that became active in editor. */
    ACTIVE_FILE_CHANGED(java.nio.file.Path.class),

    // ── Workspace ─────────────────────────────────────────────────────────────
    /** Payload: {@link java.nio.file.Path} of the new workspace root. */
    WORKSPACE_CHANGED(java.nio.file.Path.class),

    // ── Process execution ────────────────────────────────────────────────────
    /** Payload: {@link String} — the command that started running. */
    PROCESS_STARTED(String.class),

    /** Payload: {@link Integer} — exit code of the terminated process. */
    PROCESS_STOPPED(Integer.class),

    // ── Editor state ─────────────────────────────────────────────────────────
    /**
     * Payload: {@code int[2]} where [0]=line (1-indexed), [1]=column (1-indexed).
     */
    CURSOR_MOVED(int[].class),

    /** Payload: {@link String} — display name of the current language. */
    LANGUAGE_CHANGED(String.class),

    /** Payload: {@link Boolean} — {@code true} if active file has unsaved changes. */
    DIRTY_STATE_CHANGED(Boolean.class);

    // ─────────────────────────────────────────────────────────────────────────

    /** The expected Java type of the payload object for this event. */
    public final Class<?> payloadType;

    EditorEvent(Class<?> payloadType) {
        this.payloadType = payloadType;
    }
}
