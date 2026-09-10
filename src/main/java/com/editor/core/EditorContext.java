package com.editor.core;

import com.editor.exec.LanguageCommandMap;
import com.editor.exec.ProcessRunner;
import com.editor.security.SandboxedFileSystem;
import com.editor.security.SecureFileSystem;

import java.nio.file.Path;
import java.util.logging.Logger;

/**
 * Singleton dependency-injection root for the entire editor application.
 *
 * <p>All shared services are created once here and passed to UI components
 * via constructor injection, eliminating tight coupling and enabling testability.
 *
 * <h3>Services provided:</h3>
 * <ul>
 *   <li>{@link SecureFileSystem} — sandboxed file I/O</li>
 *   <li>{@link EventBus} — typed inter-component event bus</li>
 *   <li>{@link ProcessRunner} — async CLI execution engine</li>
 *   <li>{@link LanguageCommandMap} — language-to-command resolution</li>
 * </ul>
 *
 * <h3>Initialization:</h3>
 * <pre>{@code
 * // In App.start():
 * EditorContext.initialize(workspacePath);
 * EditorContext ctx = EditorContext.getInstance();
 * }</pre>
 *
 * <p>This class is <b>thread-safe</b> after initialization.
 */
public final class EditorContext {

    private static final Logger LOG = Logger.getLogger(EditorContext.class.getName());

    /** The single instance; volatile for safe double-checked locking. */
    private static volatile EditorContext instance;

    // ── Services ─────────────────────────────────────────────────────────────

    private final EventBus eventBus;
    private final SecureFileSystem secureFileSystem;
    private final ProcessRunner processRunner;
    private final LanguageCommandMap languageCommandMap;

    // ─────────────────────────────────────────────────────────────────────────

    private EditorContext(Path workspaceRoot) {
        this.eventBus          = new EventBus();
        this.secureFileSystem  = new SandboxedFileSystem(workspaceRoot);
        this.languageCommandMap = new LanguageCommandMap();
        this.processRunner     = new ProcessRunner();
        LOG.info("[EditorContext] Initialized. Workspace: " + workspaceRoot);
    }

    /**
     * Initializes the singleton with the given workspace root.
     *
     * <p>Must be called exactly once before any call to {@link #getInstance()}.
     *
     * @param workspaceRoot the starting workspace directory
     * @throws IllegalStateException if called a second time
     */
    public static synchronized void initialize(Path workspaceRoot) {
        if (instance != null) {
            LOG.warning("[EditorContext] Already initialized — re-initialize is a no-op.");
            return;
        }
        instance = new EditorContext(workspaceRoot);
    }

    /**
     * Returns the singleton instance.
     *
     * @throws IllegalStateException if {@link #initialize} has not been called
     */
    public static EditorContext getInstance() {
        EditorContext ctx = instance;
        if (ctx == null) {
            throw new IllegalStateException(
                    "EditorContext not initialized. Call EditorContext.initialize(workspacePath) first.");
        }
        return ctx;
    }

    // ── Service accessors ─────────────────────────────────────────────────────

    /** Returns the typed, thread-safe event bus. */
    public EventBus getEventBus() {
        return eventBus;
    }

    /** Returns the sandbox-enforced file system. */
    public SecureFileSystem getFileSystem() {
        return secureFileSystem;
    }

    /** Returns the async CLI process runner. */
    public ProcessRunner getProcessRunner() {
        return processRunner;
    }

    /** Returns the language-to-command resolver. */
    public LanguageCommandMap getLanguageCommandMap() {
        return languageCommandMap;
    }

    /**
     * Convenience method: updates the workspace root in both the context
     * and the secure file system, then publishes a {@link EditorEvent#WORKSPACE_CHANGED} event.
     *
     * @param newRoot the new workspace root directory
     */
    public void changeWorkspace(Path newRoot) {
        secureFileSystem.setWorkspaceRoot(newRoot);
        eventBus.publish(EditorEvent.WORKSPACE_CHANGED, newRoot);
        LOG.info("[EditorContext] Workspace changed to: " + newRoot);
    }

    /**
     * Shuts down all services gracefully.
     * Call this from {@link javafx.application.Application#stop()}.
     */
    public void shutdown() {
        LOG.info("[EditorContext] Shutting down...");
        processRunner.stop();
        eventBus.clearAll();
    }
}
