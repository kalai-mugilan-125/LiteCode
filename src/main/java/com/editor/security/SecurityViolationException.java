package com.editor.security;

/**
 * Thrown when a file system operation violates the security sandbox.
 *
 * <p>Possible causes:
 * <ul>
 *   <li>Path traversal attempt (e.g., {@code ../../etc/passwd})</li>
 *   <li>Access to a path outside the declared workspace root</li>
 *   <li>Attempt to perform an operation without the required {@link FilePermission}</li>
 * </ul>
 */
public class SecurityViolationException extends RuntimeException {

    private final String attemptedPath;
    private final FilePermission requiredPermission;

    /**
     * Creates a security violation exception with a descriptive message.
     *
     * @param message           human-readable description of the violation
     * @param attemptedPath     the path that was illegally accessed
     * @param requiredPermission the permission that was missing or denied
     */
    public SecurityViolationException(String message, String attemptedPath,
                                       FilePermission requiredPermission) {
        super(message);
        this.attemptedPath = attemptedPath;
        this.requiredPermission = requiredPermission;
    }

    /**
     * Creates a security violation exception with a cause.
     *
     * @param message           human-readable description of the violation
     * @param attemptedPath     the path that was illegally accessed
     * @param requiredPermission the permission that was missing or denied
     * @param cause             the underlying exception
     */
    public SecurityViolationException(String message, String attemptedPath,
                                       FilePermission requiredPermission, Throwable cause) {
        super(message, cause);
        this.attemptedPath = attemptedPath;
        this.requiredPermission = requiredPermission;
    }

    /** Returns the path string that triggered this violation. */
    public String getAttemptedPath() {
        return attemptedPath;
    }

    /** Returns the permission that was required but not held. */
    public FilePermission getRequiredPermission() {
        return requiredPermission;
    }

    @Override
    public String toString() {
        return "SecurityViolationException{" +
                "message='" + getMessage() + '\'' +
                ", attemptedPath='" + attemptedPath + '\'' +
                ", requiredPermission=" + requiredPermission +
                '}';
    }
}
