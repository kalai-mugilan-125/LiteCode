package com.editor.exec;

import javafx.application.Platform;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Orchestrates asynchronous CLI process execution using the {@link ExecutionStrategy} pattern.
 *
 * <h3>Responsibilities:</h3>
 * <ul>
 *   <li>Delegates process <em>creation</em> to the injected {@link ExecutionStrategy}</li>
 *   <li>Streams stdout and stderr asynchronously on daemon threads</li>
 *   <li>Forwards output lines to the registered {@link #setOutputConsumer output consumer}
 *       on the JavaFX Application Thread</li>
 *   <li>Provides {@link #sendInput(String)} for interactive stdin support</li>
 *   <li>Provides {@link #stop()} for graceful process termination</li>
 * </ul>
 *
 * <p>This class is <b>thread-safe</b>. All mutable state is protected by
 * {@code synchronized} or {@link AtomicBoolean}.
 */
public final class ProcessRunner {

    private static final Logger LOG = Logger.getLogger(ProcessRunner.class.getName());

    // ── Line type enum (passed to output consumer) ────────────────────────────

    /**
     * Categorizes a line of terminal output for color-coding in the UI.
     */
    public enum LineType {
        /** Normal program output from stdout. */
        STDOUT,
        /** Error/diagnostic output from stderr. */
        STDERR,
        /** The echoed command that was executed. */
        COMMAND,
        /** Internal process lifecycle messages (start/stop/exit code). */
        SYSTEM_INFO
    }

    // ── State ─────────────────────────────────────────────────────────────────

    private final ExecutionStrategy strategy;

    private volatile Process   currentProcess;
    private volatile OutputStream stdinStream;
    private final AtomicBoolean running = new AtomicBoolean(false);

    private long startTimeMs;
    private BiConsumer<LineType, String> outputConsumer;

    // ── Constructors ─────────────────────────────────────────────────────────

    /**
     * Creates a {@code ProcessRunner} using the default {@link CliExecutionStrategy}.
     */
    public ProcessRunner() {
        this(CliExecutionStrategy.INSTANCE);
    }

    /**
     * Creates a {@code ProcessRunner} with a custom execution strategy (e.g. for testing).
     *
     * @param strategy the strategy that creates the {@link Process}
     */
    public ProcessRunner(ExecutionStrategy strategy) {
        this.strategy = strategy;
    }

    // ── Configuration ─────────────────────────────────────────────────────────

    /**
     * Registers the output consumer that receives all terminal lines.
     *
     * <p>The consumer is always called on the <em>JavaFX Application Thread</em>.
     *
     * @param consumer a callback accepting (lineType, lineText)
     */
    public void setOutputConsumer(BiConsumer<LineType, String> consumer) {
        this.outputConsumer = consumer;
    }

    /** Returns {@code true} if a process is currently running. */
    public boolean isRunning() {
        return running.get();
    }

    // ── Run ──────────────────────────────────────────────────────────────────

    /**
     * Executes a command asynchronously with a custom prompt prefix.
     *
     * <p>If a process is already running it is forcibly stopped before the new
     * command starts.
     *
     * @param command          the full command string (shell expansion is applied)
     * @param workingDirectory the directory to execute in; may be {@code null}
     * @param promptPrefix     the prompt to echo before the command (e.g. "C:\> ")
     */
    public synchronized void runCommand(String command, File workingDirectory, String promptPrefix) {
        if (running.get()) {
            stop();
        }

        running.set(true);
        startTimeMs = System.currentTimeMillis();
        emit(LineType.COMMAND, promptPrefix + command);

        CompletableFuture.runAsync(() -> executeAsync(command, workingDirectory));
    }

    /**
     * Executes a command asynchronously.
     *
     * @param command          the full command string (shell expansion is applied)
     * @param workingDirectory the directory to execute in; may be {@code null}
     */
    public synchronized void runCommand(String command, File workingDirectory) {
        runCommand(command, workingDirectory, "$ ");
    }

    // ── Stdin ─────────────────────────────────────────────────────────────────

    /**
     * Sends a line of text as stdin to the currently running process.
     *
     * <p>No-op if no process is running. The input is echoed in the terminal
     * as a {@link LineType#COMMAND} line prefixed with {@code "> "}.
     *
     * @param input the text to send (a newline is appended automatically)
     */
    public synchronized void sendInput(String input) {
        OutputStream stdin = stdinStream;
        if (!running.get() || stdin == null) return;

        try {
            // Emits standard input echo with a clear indicator
            emit(LineType.COMMAND, "  > " + input);
            stdin.write((input + "\n").getBytes(StandardCharsets.UTF_8));
            stdin.flush();
        } catch (Exception ex) {
            emit(LineType.STDERR, "[stdin write failed: " + ex.getMessage() + "]");
        }
    }

    // ── Stop ──────────────────────────────────────────────────────────────────

    /**
     * Forcibly terminates the running process.
     *
     * <p>If no process is running, this is a no-op.
     */
    public synchronized void stop() {
        Process p = currentProcess;
        if (p != null && p.isAlive()) {
            emit(LineType.SYSTEM_INFO, "[Terminating process...]");
            p.destroyForcibly();
        }
        running.set(false);
        emit(LineType.SYSTEM_INFO, "[Process stopped by user]");
    }

    // ── Private: async execution logic ────────────────────────────────────────

    private void executeAsync(String command, File workingDirectory) {
        try {
            Process process = strategy.execute(command, workingDirectory);

            synchronized (this) {
                currentProcess = process;
                stdinStream    = process.getOutputStream();
            }

            LOG.info("[ProcessRunner] Started via " + strategy.getName() + ": " + command);

            // Stream stdout asynchronously
            CompletableFuture<Void> stdoutDone = CompletableFuture.runAsync(() ->
                    streamLines(process.getInputStream(), LineType.STDOUT));

            // Stream stderr asynchronously
            CompletableFuture<Void> stderrDone = CompletableFuture.runAsync(() ->
                    streamLines(process.getErrorStream(), LineType.STDERR));

            // Wait for both readers to finish, then for the process
            CompletableFuture.allOf(stdoutDone, stderrDone).join();
            int exitCode = process.waitFor();
            double elapsed = (System.currentTimeMillis() - startTimeMs) / 1000.0;

            emit(LineType.SYSTEM_INFO,
                    String.format("[Process exited with code %d in %.2fs]", exitCode, elapsed));

        } catch (Exception ex) {
            LOG.log(Level.WARNING, "[ProcessRunner] Execution error", ex);
            emit(LineType.STDERR, "[Execution error: " + ex.getMessage() + "]");
        } finally {
            synchronized (this) {
                running.set(false);
                currentProcess = null;
                stdinStream    = null;
            }
        }
    }

    /** Reads all lines from an input stream and emits them with the given type. */
    private void streamLines(java.io.InputStream stream, LineType type) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                emit(type, line);
            }
        } catch (Exception ignored) {
            // Stream closed — normal on process termination
        }
    }

    /** Dispatches a line to the output consumer on the FX Application Thread. */
    private void emit(LineType type, String text) {
        BiConsumer<LineType, String> consumer = outputConsumer;
        if (consumer == null) return;
        if (Platform.isFxApplicationThread()) {
            consumer.accept(type, text);
        } else {
            Platform.runLater(() -> consumer.accept(type, text));
        }
    }
}
