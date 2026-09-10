package com.editor.exec;

import java.util.Arrays;
import java.util.List;

/**
 * Defines the available shell types for command execution.
 */
public enum ShellType {
    
    POWERSHELL("🐚 PowerShell"),
    CMD("⚡ Command Prompt"),
    BASH("🐧 Bash");

    private final String displayName;
    
    private static final boolean IS_WINDOWS = System.getProperty("os.name", "").toLowerCase().contains("win");

    ShellType(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    /**
     * Builds the ProcessBuilder arguments for the given command in this shell.
     */
    public List<String> buildArgs(String command) {
        switch (this) {
            case POWERSHELL:
                return Arrays.asList("powershell.exe", "-NoLogo", "-NoProfile", "-ExecutionPolicy", "Bypass", "-Command", command);
            case CMD:
                return Arrays.asList("cmd.exe", "/d", "/c", command);
            case BASH:
                return Arrays.asList("sh", "-c", command);
            default:
                throw new IllegalStateException("Unknown shell type: " + this);
        }
    }

    /**
     * Generates the prompt string for a given working directory.
     */
    public String generatePrompt(String directoryPath) {
        switch (this) {
            case POWERSHELL:
                return "PS " + directoryPath + "> ";
            case CMD:
                return directoryPath + "> ";
            case BASH:
                return directoryPath + "$ ";
            default:
                return directoryPath + "> ";
        }
    }

    /**
     * Returns the default shell for the current operating system.
     */
    public static ShellType getDefault() {
        return IS_WINDOWS ? POWERSHELL : BASH;
    }
}
