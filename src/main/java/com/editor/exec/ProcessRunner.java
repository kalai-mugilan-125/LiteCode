package com.editor.exec;

import javafx.application.Platform;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

public class ProcessRunner {

    public enum LineType {
        STDOUT,
        STDERR,
        COMMAND,
        SYSTEM_INFO
    }

    private Process currentProcess;
    private final AtomicBoolean isRunning = new AtomicBoolean(false);
    private long startTime;
    private BiConsumer<LineType, String> outputConsumer;

    public void setOutputConsumer(BiConsumer<LineType, String> consumer) {
        this.outputConsumer = consumer;
    }

    public boolean isRunning() {
        return isRunning.get();
    }

    public synchronized void runCommand(String command, File workingDirectory) {
        if (isRunning.get()) {
            stop();
        }

        isRunning.set(true);
        startTime = System.currentTimeMillis();
        emit(LineType.COMMAND, "$ " + command);

        CompletableFuture.runAsync(() -> {
            try {
                ProcessBuilder pb;
                boolean isWindows = System.getProperty("os.name").toLowerCase().contains("win");
                if (isWindows) {
                    // /d disables AutoRun (prevents fastfetch/banner contamination), /c runs command
                    pb = new ProcessBuilder("cmd.exe", "/d", "/c", command);
                } else {
                    pb = new ProcessBuilder("sh", "-c", command);
                }

                if (workingDirectory != null && workingDirectory.exists()) {
                    pb.directory(workingDirectory);
                }

                pb.redirectErrorStream(false);
                currentProcess = pb.start();

                // Stream stdout
                CompletableFuture<Void> stdoutFuture = CompletableFuture.runAsync(() -> {
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(currentProcess.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            emit(LineType.STDOUT, line);
                        }
                    } catch (Exception ignored) {
                    }
                });

                // Stream stderr
                CompletableFuture<Void> stderrFuture = CompletableFuture.runAsync(() -> {
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(currentProcess.getErrorStream(), StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            emit(LineType.STDERR, line);
                        }
                    } catch (Exception ignored) {
                    }
                });

                // Wait for readers and process termination
                CompletableFuture.allOf(stdoutFuture, stderrFuture).join();
                int exitCode = currentProcess.waitFor();
                double durationSec = (System.currentTimeMillis() - startTime) / 1000.0;

                emit(LineType.SYSTEM_INFO, String.format("[Process completed with exit code %d in %.2fs]", exitCode, durationSec));
            } catch (Exception e) {
                emit(LineType.STDERR, "[Execution error: " + e.getMessage() + "]");
            } finally {
                isRunning.set(false);
                currentProcess = null;
            }
        });
    }

    public synchronized void stop() {
        if (currentProcess != null && currentProcess.isAlive()) {
            emit(LineType.SYSTEM_INFO, "[Terminating process...]");
            currentProcess.destroyForcibly();
            isRunning.set(false);
            emit(LineType.SYSTEM_INFO, "[Process stopped by user]");
        }
    }

    private void emit(LineType type, String text) {
        if (outputConsumer != null) {
            Platform.runLater(() -> outputConsumer.accept(type, text));
        }
    }
}
