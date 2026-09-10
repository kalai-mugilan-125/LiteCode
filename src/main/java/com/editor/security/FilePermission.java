package com.editor.security;

/**
 * Represents discrete access permissions for file system operations.
 * Used by {@link SecureFileSystem} to enforce sandboxed workspace boundaries.
 */
public enum FilePermission {

    /** Permission to read file content. */
    READ,

    /** Permission to write (create or modify) file content. */
    WRITE,

    /** Permission to execute a file as a process. */
    EXECUTE,

    /** Permission to delete a file or directory. */
    DELETE,

    /** Permission to list directory contents. */
    LIST_DIRECTORY
}
