package com.editor.exec;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LanguageCommandMap {

    public static class CommandConfig {
        public String name;
        public String command;
        public String workingDir;

        public CommandConfig(String name, String command, String workingDir) {
            this.name = name;
            this.command = command;
            this.workingDir = workingDir;
        }
    }

    private final Map<String, CommandConfig> configs = new HashMap<>();

    public LanguageCommandMap() {
        initDefaults();
        loadFromJson(Path.of("languages.json"));
    }

    private void initDefaults() {
        configs.put(".java", new CommandConfig("Java", "javac \"%FILE%\" && java -cp \"%DIR%\" \"%CLASS%\"", "%DIR%"));
        configs.put(".py", new CommandConfig("Python", "python -u \"%FILE%\"", "%DIR%"));
        configs.put(".cpp", new CommandConfig("C++", "g++ \"%FILE%\" -std=c++20 -o \"%OUT%\" && \"%OUT%\"", "%DIR%"));
        configs.put(".cc", new CommandConfig("C++", "g++ \"%FILE%\" -std=c++20 -o \"%OUT%\" && \"%OUT%\"", "%DIR%"));
        configs.put(".c", new CommandConfig("C", "gcc \"%FILE%\" -o \"%OUT%\" && \"%OUT%\"", "%DIR%"));
        configs.put(".js", new CommandConfig("JavaScript", "node \"%FILE%\"", "%DIR%"));
        configs.put(".ts", new CommandConfig("TypeScript", "npx ts-node \"%FILE%\"", "%DIR%"));
        configs.put(".rs", new CommandConfig("Rust", "rustc \"%FILE%\" -o \"%OUT%\" && \"%OUT%\"", "%DIR%"));
        configs.put(".go", new CommandConfig("Go", "go run \"%FILE%\"", "%DIR%"));
    }

    public void loadFromJson(Path jsonPath) {
        if (!Files.exists(jsonPath)) return;
        try {
            String content = Files.readString(jsonPath);
            // Lightweight regex parsing of languages.json
            Pattern blockPattern = Pattern.compile("\"([^\"]+)\"\\s*:\\s*\\{([^}]+)\\}");
            Matcher m = blockPattern.matcher(content);
            while (m.find()) {
                String body = m.group(2);
                Pattern cmdPattern = Pattern.compile("\"command\"\\s*:\\s*\"([^\"]+)\"");
                Pattern extPattern = Pattern.compile("\"extensions\"\\s*:\\s*\\[([^\\]]+)\\]");

                Matcher cmdMatcher = cmdPattern.matcher(body);
                Matcher extMatcher = extPattern.matcher(body);

                if (cmdMatcher.find() && extMatcher.find()) {
                    String cmd = cmdMatcher.group(1).replace("\\\"", "\"");
                    String exts = extMatcher.group(1);
                    for (String ext : exts.split(",")) {
                        ext = ext.trim().replace("\"", "");
                        if (!ext.isEmpty()) {
                            configs.put(ext, new CommandConfig(ext, cmd, "%DIR%"));
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    public boolean hasRunnerFor(File file) {
        if (file == null) return false;
        String name = file.getName().toLowerCase();
        int dot = name.lastIndexOf('.');
        if (dot < 0) return false;
        return configs.containsKey(name.substring(dot));
    }

    public String resolveCommand(File file) {
        if (file == null) return null;
        String name = file.getName().toLowerCase();
        int dot = name.lastIndexOf('.');
        if (dot < 0) return null;

        String ext = name.substring(dot);
        CommandConfig cfg = configs.get(ext);
        if (cfg == null) return null;

        String cmd = cfg.command;
        String filePath = file.getAbsolutePath();
        String parentDir = file.getParent() != null ? file.getParent() : ".";
        String baseName = file.getName().substring(0, dot);

        boolean isWin = System.getProperty("os.name").toLowerCase().contains("win");
        String outPath = parentDir + File.separator + baseName + (isWin ? ".exe" : "");

        cmd = cmd.replace("%FILE%", filePath)
                 .replace("%DIR%", parentDir)
                 .replace("%CLASS%", baseName)
                 .replace("%OUT%", outPath);

        return cmd;
    }

    public String getLanguageName(File file) {
        if (file == null) return "Plain Text";
        String name = file.getName().toLowerCase();
        int dot = name.lastIndexOf('.');
        if (dot < 0) return "Plain Text";
        String ext = name.substring(dot);
        CommandConfig cfg = configs.get(ext);
        return cfg != null ? cfg.name : "Plain Text";
    }
}
