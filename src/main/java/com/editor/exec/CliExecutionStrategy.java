package com.editor.exec;

import java.io.File;
import java.util.List;

/**
 * {@link ExecutionStrategy} implementation that launches processes via the
 * operating system's native command shell.
 *
 * <p>Supports switching between PowerShell, Command Prompt, and Bash using {@link ShellType}.
 */
public final class CliExecutionStrategy implements ExecutionStrategy {

    /** Shared stateless instance (defaults to system default shell). */
    public static final CliExecutionStrategy INSTANCE = new CliExecutionStrategy();

    private volatile ShellType activeShell = ShellType.getDefault();

    private CliExecutionStrategy() {}

    /**
     * Sets the active shell type (e.g. POWERSHELL or CMD).
     */
    public void setActiveShell(ShellType shell) {
        if (shell != null) {
            this.activeShell = shell;
        }
    }

    /**
     * Gets the active shell type.
     */
    public ShellType getActiveShell() {
        return activeShell;
    }

    @Override
    public Process execute(String command, File workingDirectory) throws Exception {
        List<String> args = activeShell.buildArgs(command);
        ProcessBuilder pb = new ProcessBuilder(args);
        pb.redirectErrorStream(false); // keep stderr separate for color-coding

        if (workingDirectory != null && workingDirectory.exists()) {
            pb.directory(workingDirectory);
        }

        // Inherit PATH and other environment variables from the JVM process
        pb.environment().putAll(System.getenv());

        return pb.start();
    }

    @Override
    public String getName() {
        return activeShell.getDisplayName();
    }
}
