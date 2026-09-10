package com.editor.exec;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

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
        try {
            Path appDir = Path.of(LanguageCommandMap.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParent();
            if (appDir != null) {
                loadFromJson(appDir.resolve("languages.json"));
                if (appDir.getParent() != null) {
                    loadFromJson(appDir.getParent().resolve("languages.json"));
                }
            }
        } catch (Exception ignored) {
        }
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
            JsonObject root = JsonParser.parseString(content).getAsJsonObject();
            for (String key : root.keySet()) {
                JsonElement el = root.get(key);
                if (el != null && el.isJsonObject()) {
                    JsonObject obj = el.getAsJsonObject();
                    if (obj.has("command") && obj.has("extensions")) {
                        String cmd = obj.get("command").getAsString();
                        String name = obj.has("name") ? obj.get("name").getAsString() : key;
                        JsonArray exts = obj.getAsJsonArray("extensions");
                        for (JsonElement extEl : exts) {
                            String ext = extEl.getAsString().trim();
                            if (!ext.isEmpty()) {
                                configs.put(ext, new CommandConfig(name, cmd, "%DIR%"));
                            }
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
