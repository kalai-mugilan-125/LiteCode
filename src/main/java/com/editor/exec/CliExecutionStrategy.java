package com.editor.exec;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * {@link ExecutionStrategy} implementation that launches processes via the
 * operating system's native command shell.
 *
 * <h3>Platform behaviour:</h3>
 * <ul>
 *   <li><b>Windows</b>: {@code cmd.exe /d /c <command>}</li>
 *   <li><b>Unix/macOS</b>: {@code sh -c <command>}</li>
 * </ul>
 *
 * <p>The command string is passed as a <em>single token</em> to the shell,
 * allowing compound commands ({@code javac Foo.java && java Foo}).
 * This is intentional: the shell handles tokenization internally, and the
 * user-supplied command string is never further interpolated by Java string
 * operations, preventing a class of injection vulnerabilities.
 *
 * <p>The working directory is set via {@link ProcessBuilder#directory(File)},
 * not via {@code cd} in the command itself, so it is always safe.
 */
public final class CliExecutionStrategy implements ExecutionStrategy {

    private static final boolean IS_WINDOWS =
            System.getProperty("os.name", "").toLowerCase().contains("win");

    /** Shared stateless instance. */
    public static final CliExecutionStrategy INSTANCE = new CliExecutionStrategy();

    private CliExecutionStrategy() {}

    @Override
    public Process execute(String command, File workingDirectory) throws Exception {
        List<String> args = buildArgs(command);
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
        return IS_WINDOWS ? "CLI (cmd.exe)" : "Shell (sh)";
    }

    /**
     * Builds the argument list for {@link ProcessBuilder}.
     *
     * @param command the raw user command string
     * @return a list suitable for {@code new ProcessBuilder(list)}
     */
    private static List<String> buildArgs(String command) {
        if (IS_WINDOWS) {
            return Arrays.asList("cmd.exe", "/d", "/c", command);
        } else {
            return Arrays.asList("sh", "-c", command);
        }
    }
}
