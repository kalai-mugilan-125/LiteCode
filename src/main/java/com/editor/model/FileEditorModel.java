package com.editor.model;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Pure data model representing a single open file buffer in the editor.
 *
 * <p>This class holds <em>only data</em> — no JavaFX nodes, no UI references.
 * The UI layer ({@code EditorTabPane}) holds a reference to this model and
 * observes it for changes via the {@link com.editor.core.EventBus}.
 *
 * <h3>Dirty tracking:</h3>
 * A file is considered "dirty" (unsaved) when its current {@link #getContent()}
 * differs from {@link #getSavedContent()}. The UI shows a {@code *} indicator.
 */
public final class FileEditorModel {

    /** Absolute path of the file on disk. {@code null} for unsaved untitled buffers. */
    private Path filePath;

    /** Display name shown in the tab header. Never null. */
    private String displayName;

    /** Current in-editor text content (may differ from disk). */
    private String content;

    /**
     * Last content that was successfully written to disk.
     * Used to compute the dirty state without expensive diff.
     */
    private String savedContent;

    /** Whether this buffer has changes not yet written to disk. */
    private boolean dirty;

    /**
     * Creates a model for a new untitled file buffer.
     *
     * @param displayName the tab label (e.g. {@code "Untitled-1"})
     */
    public FileEditorModel(String displayName) {
        this.filePath     = null;
        this.displayName  = Objects.requireNonNull(displayName, "displayName");
        this.content      = "";
        this.savedContent = "";
        this.dirty        = false;
    }

    /**
     * Creates a model for an existing file loaded from disk.
     *
     * @param filePath    the absolute file path
     * @param displayName the tab label (typically the file name)
     * @param content     the file content as read from disk
     */
    public FileEditorModel(Path filePath, String displayName, String content) {
        this.filePath     = Objects.requireNonNull(filePath, "filePath");
        this.displayName  = Objects.requireNonNull(displayName, "displayName");
        this.content      = Objects.requireNonNullElse(content, "");
        this.savedContent = this.content;
        this.dirty        = false;
    }

    // ── Getters ───────────────────────────────────────────────────────────────

    /** Returns the absolute file path, or {@code null} for untitled buffers. */
    public Path getFilePath() { return filePath; }

    /** Returns the display name shown in the tab header. */
    public String getDisplayName() { return displayName; }

    /** Returns the current in-memory content of this buffer. */
    public String getContent() { return content; }

    /** Returns the content as it was last saved to disk. */
    public String getSavedContent() { return savedContent; }

    /** Returns {@code true} if the buffer has unsaved changes. */
    public boolean isDirty() { return dirty; }

    // ── Mutators ──────────────────────────────────────────────────────────────

    /**
     * Updates the in-memory content and recomputes the dirty flag.
     *
     * @param newContent the current text in the editor widget
     */
    public void setContent(String newContent) {
        this.content = Objects.requireNonNullElse(newContent, "");
        this.dirty = !this.content.equals(this.savedContent);
    }

    /**
     * Records a successful save: updates {@code savedContent},
     * sets {@code filePath} (for previously untitled files),
     * and clears the dirty flag.
     *
     * @param savedPath    the path the file was saved to
     * @param savedContent the exact content written to disk
     */
    public void markSaved(Path savedPath, String savedContent) {
        this.filePath      = Objects.requireNonNull(savedPath);
        this.displayName   = savedPath.getFileName().toString();
        this.savedContent  = Objects.requireNonNullElse(savedContent, "");
        this.content       = this.savedContent;
        this.dirty         = false;
    }

    /**
     * Returns the tab label with a {@code *} suffix if dirty.
     *
     * <p>Example: {@code "Main.java *"} when dirty, {@code "Main.java"} when clean.
     */
    public String getTabLabel() {
        return dirty ? displayName + " *" : displayName;
    }

    /** Returns the file extension (lower-case, including the dot), or {@code ""} if none. */
    public String getExtension() {
        if (filePath == null) return "";
        String name = filePath.getFileName().toString().toLowerCase();
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot) : "";
    }

    /**
     * Returns {@code true} if this model represents the same file as {@code path}.
     *
     * @param path the path to compare against (may be null)
     */
    public boolean matchesPath(Path path) {
        if (filePath == null || path == null) return false;
        return filePath.equals(path.toAbsolutePath().normalize());
    }

    @Override
    public String toString() {
        return "FileEditorModel{displayName='" + displayName + "', dirty=" + dirty
                + ", path=" + filePath + '}';
    }
}
