package com.editor.security;

import java.nio.file.Path;
import java.util.List;

/**
 * Contract for a security-enforced file system used by the editor.
 *
 * <p>All file operations must pass through this interface to guarantee:
 * <ul>
 *   <li>Workspace boundary enforcement (no path traversal)</li>
 *   <li>Permission checks before read/write/delete</li>
 *   <li>Atomic write semantics</li>
 * </ul>
 *
 * <p>Implementations must throw {@link SecurityViolationException} on any
 * policy violation rather than silently failing.
 */
public interface SecureFileSystem {

    /**
     * Returns the workspace root that this file system is anchored to.
     * All paths must fall within this root.
     */
    Path getWorkspaceRoot();

    /**
     * Updates the workspace root, re-anchoring the sandbox boundary.
     *
     * @param newRoot the new workspace root directory
     */
    void setWorkspaceRoot(Path newRoot);

    /**
     * Resolves and validates a user-supplied path string against the workspace root.
     *
     * <p>This method normalizes the path, resolves it relative to {@code base},
     * and verifies it does not escape the workspace root via {@code ..} segments
     * or symlink tricks.
     *
     * @param base      the directory to resolve relative paths against
     * @param userInput the raw path string (may be relative or absolute)
     * @return the canonicalized, safe absolute path
     * @throws SecurityViolationException if the resolved path escapes the workspace
     */
    Path resolveSafe(Path base, String userInput);

    /**
     * Checks whether the given path is within the sandbox boundary.
     *
     * @param path the path to check
     * @return {@code true} if the path is safely within the workspace root
     */
    boolean isWithinSandbox(Path path);

    /**
     * Reads the full text content of a file.
     *
     * @param path the file to read (must be within sandbox)
     * @return the file content as a UTF-8 string
     * @throws SecurityViolationException if the path is outside the workspace
     * @throws java.io.IOException        if reading fails
     */
    String readFile(Path path) throws java.io.IOException;

    /**
     * Atomically writes content to a file using a temp-file-then-move strategy.
     *
     * <p>Write steps:
     * <ol>
     *   <li>Write content to {@code path.parent/.tmp_<random>}</li>
     *   <li>Flush and close the temp file</li>
     *   <li>{@code Files.move(tmp, path, ATOMIC_MOVE, REPLACE_EXISTING)}</li>
     * </ol>
     *
     * @param path    the destination file (must be within sandbox)
     * @param content the UTF-8 string content to write
     * @throws SecurityViolationException if the path is outside the workspace
     * @throws java.io.IOException        if writing or the atomic move fails
     */
    void writeFileAtomic(Path path, String content) throws java.io.IOException;

    /**
     * Deletes a file, subject to permission checks.
     *
     * @param path the file to delete (must be within sandbox)
     * @throws SecurityViolationException if the path is outside the workspace or delete is denied
     * @throws java.io.IOException        if deletion fails
     */
    void deleteFile(Path path) throws java.io.IOException;

    /**
     * Creates all required parent directories for the given path.
     *
     * @param path the path whose parents should be created
     * @throws SecurityViolationException if any parent would be outside the workspace
     * @throws java.io.IOException        if directory creation fails
     */
    void createDirectories(Path path) throws java.io.IOException;

    /**
     * Returns a flat list of all direct children (files and directories) of a directory.
     *
     * @param directory the directory to list
     * @return list of child paths, empty if the directory is empty or unreadable
     * @throws SecurityViolationException if directory is outside the workspace
     */
    List<Path> listDirectory(Path directory);

    /**
     * Renames (moves) a file or directory within the workspace.
     *
     * @param source the existing path
     * @param target the new path
     * @throws SecurityViolationException if either path is outside the workspace
     * @throws java.io.IOException        if the rename fails
     */
    void renameFile(Path source, Path target) throws java.io.IOException;
}
