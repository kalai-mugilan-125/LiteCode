package com.editor.exec;

import java.io.File;

/**
 * Strategy interface for executing a CLI command in a given working directory.
 *
 * <p>This follows the <em>Strategy Pattern</em>: {@link ProcessRunner} delegates
 * the actual process creation to a {@code ExecutionStrategy} implementation,
 * making it trivial to swap out the execution mechanism (e.g., for testing with
 * a mock, or for future PTY-based execution).
 *
 * <h3>Contract:</h3>
 * <ul>
 *   <li>Implementations must be non-blocking — they start the process and return
 *       the {@link Process} handle immediately.</li>
 *   <li>The caller ({@link ProcessRunner}) is responsible for reading stdout/stderr
 *       and waiting for exit.</li>
 *   <li>Implementations must never pass the raw command string directly to a shell
 *       via string concatenation — use {@link ProcessBuilder} with tokenized args.</li>
 * </ul>
 */
public interface ExecutionStrategy {

    /**
     * Starts the given command and returns the live {@link Process}.
     *
     * @param command          the full command string (may include arguments)
     * @param workingDirectory the directory to run the process in; may be {@code null}
     *                         to inherit the JVM's current working directory
     * @return the started {@link Process}, ready for I/O interaction
     * @throws Exception if the process could not be started (e.g., binary not found)
     */
    Process execute(String command, File workingDirectory) throws Exception;

    /**
     * Returns a human-readable name for this strategy (used in log messages).
     *
     * @return strategy display name, e.g. {@code "CLI (cmd.exe)"} or {@code "Shell (bash)"}
     */
    String getName();
}
