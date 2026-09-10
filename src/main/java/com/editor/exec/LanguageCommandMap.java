package com.editor.exec;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.logging.Logger;

/**
 * Resolves a file's language and execution command from its extension.
 *
 * <h3>Design:</h3>
 * <ul>
 *   <li>Built-in defaults for common languages (Java, Python, C/C++, JS, TS, Rust, Go).</li>
 *   <li>Overridable via a {@code languages.json} file in the workspace root.</li>
 *   <li>Immutable {@link CommandConfig} objects constructed via the inner {@link Builder}.</li>
 *   <li>Placeholder expansion is centralized in {@link #resolveCommand}.</li>
 * </ul>
 *
 * <h3>languages.json format:</h3>
 * <pre>{@code
 * {
 *   "java": {
 *     "name": "Java",
 *     "extensions": [".java"],
 *     "command": "javac \"%FILE%\" && java -cp \"%DIR%\" \"%CLASS%\""
 *   }
 * }
 * }</pre>
 */
public final class LanguageCommandMap {

    private static final Logger LOG = Logger.getLogger(LanguageCommandMap.class.getName());

    // ── CommandConfig ─────────────────────────────────────────────────────────

    /**
     * Immutable configuration for a language's execution command.
     * Constructed via {@link Builder}.
     */
    public static final class CommandConfig {

        /** Display name of the language (e.g. {@code "Java"}). */
        public final String name;

        /**
         * Command template with placeholders:
         * <ul>
         *   <li>{@code %FILE%} — absolute path of the source file</li>
         *   <li>{@code %DIR%}  — parent directory of the source file</li>
         *   <li>{@code %CLASS%} — file name without extension (for Java class name)</li>
         *   <li>{@code %OUT%}  — output binary path ({@code DIR/CLASS} or {@code DIR/CLASS.exe})</li>
         * </ul>
         */
        public final String commandTemplate;

        private CommandConfig(Builder b) {
            this.name            = b.name;
            this.commandTemplate = b.commandTemplate;
        }

        /** Fluent builder for {@link CommandConfig}. */
        public static final class Builder {
            private String name;
            private String commandTemplate;

            public Builder name(String name) {
                this.name = Objects.requireNonNull(name, "name");
                return this;
            }

            public Builder commandTemplate(String commandTemplate) {
                this.commandTemplate = Objects.requireNonNull(commandTemplate, "commandTemplate");
                return this;
            }

            public CommandConfig build() {
                Objects.requireNonNull(name, "name is required");
                Objects.requireNonNull(commandTemplate, "commandTemplate is required");
                return new CommandConfig(this);
            }
        }
    }

    // ── Registry ──────────────────────────────────────────────────────────────

    /** Maps lowercase file extension (e.g. {@code ".java"}) → config. */
    private final Map<String, CommandConfig> registry = new LinkedHashMap<>();

    public LanguageCommandMap() {
        initDefaults();
        // Load overrides from working dir and JAR directory
        loadFromJson(Path.of("languages.json"));
        tryLoadFromJarDir();
    }

    // ── Defaults ──────────────────────────────────────────────────────────────

    private void initDefaults() {
        register(".java", new CommandConfig.Builder()
                .name("Java")
                .commandTemplate("javac \"%FILE%\" && java -cp \"%DIR%\" \"%CLASS%\"")
                .build());

        register(".py", new CommandConfig.Builder()
                .name("Python")
                .commandTemplate("python -u \"%FILE%\"")
                .build());

        register(".cpp", new CommandConfig.Builder()
                .name("C++")
                .commandTemplate("g++ \"%FILE%\" -std=c++20 -o \"%OUT%\" && \"%OUT%\"")
                .build());

        register(".cc", new CommandConfig.Builder()
                .name("C++")
                .commandTemplate("g++ \"%FILE%\" -std=c++20 -o \"%OUT%\" && \"%OUT%\"")
                .build());

        register(".c", new CommandConfig.Builder()
                .name("C")
                .commandTemplate("gcc \"%FILE%\" -o \"%OUT%\" && \"%OUT%\"")
                .build());

        register(".js", new CommandConfig.Builder()
                .name("JavaScript")
                .commandTemplate("node \"%FILE%\"")
                .build());

        register(".ts", new CommandConfig.Builder()
                .name("TypeScript")
                .commandTemplate("npx ts-node \"%FILE%\"")
                .build());

        register(".rs", new CommandConfig.Builder()
                .name("Rust")
                .commandTemplate("rustc \"%FILE%\" -o \"%OUT%\" && \"%OUT%\"")
                .build());

        register(".go", new CommandConfig.Builder()
                .name("Go")
                .commandTemplate("go run \"%FILE%\"")
                .build());

        register(".rb", new CommandConfig.Builder()
                .name("Ruby")
                .commandTemplate("ruby \"%FILE%\"")
                .build());

        register(".sh", new CommandConfig.Builder()
                .name("Shell")
                .commandTemplate("bash \"%FILE%\"")
                .build());

        register(".kt", new CommandConfig.Builder()
                .name("Kotlin")
                .commandTemplate("kotlinc \"%FILE%\" -include-runtime -d \"%OUT%.jar\" && java -jar \"%OUT%.jar\"")
                .build());
    }

    private void register(String extension, CommandConfig config) {
        registry.put(extension.toLowerCase(), config);
    }

    // ── JSON loading ──────────────────────────────────────────────────────────

    /**
     * Loads (or overrides) language configs from a JSON file.
     *
     * <p>Unknown extensions are added; existing extensions are overwritten.
     * Malformed entries are silently skipped.
     *
     * @param jsonPath path to the {@code languages.json} file
     */
    public void loadFromJson(Path jsonPath) {
        if (!Files.exists(jsonPath)) return;
        try {
            String content = Files.readString(jsonPath);
            JsonObject root = JsonParser.parseString(content).getAsJsonObject();
            for (String key : root.keySet()) {
                JsonElement el = root.get(key);
                if (el == null || !el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();
                if (!obj.has("command") || !obj.has("extensions")) continue;

                String cmd  = obj.get("command").getAsString();
                String name = obj.has("name") ? obj.get("name").getAsString() : key;
                JsonArray exts = obj.getAsJsonArray("extensions");

                for (JsonElement extEl : exts) {
                    String ext = extEl.getAsString().trim().toLowerCase();
                    if (!ext.isEmpty()) {
                        registry.put(ext, new CommandConfig.Builder()
                                .name(name)
                                .commandTemplate(cmd)
                                .build());
                    }
                }
            }
            LOG.info("[LanguageCommandMap] Loaded overrides from: " + jsonPath);
        } catch (Exception ex) {
            LOG.warning("[LanguageCommandMap] Failed to load " + jsonPath + ": " + ex.getMessage());
        }
    }

    private void tryLoadFromJarDir() {
        try {
            Path jarDir = Path.of(
                    LanguageCommandMap.class.getProtectionDomain()
                            .getCodeSource().getLocation().toURI()).getParent();
            if (jarDir != null) {
                loadFromJson(jarDir.resolve("languages.json"));
                if (jarDir.getParent() != null) {
                    loadFromJson(jarDir.getParent().resolve("languages.json"));
                }
            }
        } catch (Exception ignored) {}
    }

    // ── Public API ────────────────────────────────────────────────────────────

    /**
     * Returns {@code true} if a runner is configured for the given file's extension.
     *
     * @param file the source file to check
     */
    public boolean hasRunnerFor(File file) {
        return getConfig(file) != null;
    }

    /**
     * Resolves the fully expanded execution command for a given file.
     *
     * <p>Placeholder substitution:
     * <ul>
     *   <li>{@code %FILE%} → absolute path of the source file</li>
     *   <li>{@code %DIR%}  → parent directory of the source file</li>
     *   <li>{@code %CLASS%} → base name without extension</li>
     *   <li>{@code %OUT%}  → {@code DIR/CLASS[.exe on Windows]}</li>
     * </ul>
     *
     * @param file the source file to run
     * @return the expanded command string, or {@code null} if no runner is configured
     */
    public String resolveCommand(File file) {
        CommandConfig cfg = getConfig(file);
        if (cfg == null) return null;

        boolean isWindows = System.getProperty("os.name", "").toLowerCase().contains("win");
        String filePath = file.getAbsolutePath();
        String dirPath  = file.getParent() != null ? file.getParent() : ".";
        String ext      = getExtension(file.getName());
        String baseName = ext.isEmpty()
                ? file.getName()
                : file.getName().substring(0, file.getName().length() - ext.length());
        String outPath  = dirPath + File.separator + baseName + (isWindows ? ".exe" : "");

        return cfg.commandTemplate
                .replace("%FILE%",  filePath)
                .replace("%DIR%",   dirPath)
                .replace("%CLASS%", baseName)
                .replace("%OUT%",   outPath);
    }

    /**
     * Returns the human-readable language name for a file, or {@code "Plain Text"}.
     *
     * @param file the file to inspect
     */
    public String getLanguageName(File file) {
        CommandConfig cfg = getConfig(file);
        return cfg != null ? cfg.name : "Plain Text";
    }

    /**
     * Returns all registered extension → config mappings (unmodifiable view).
     */
    public Map<String, CommandConfig> getAllConfigs() {
        return Collections.unmodifiableMap(registry);
    }

    // ── Private helpers ───────────────────────────────────────────────────────

    private CommandConfig getConfig(File file) {
        if (file == null) return null;
        String ext = getExtension(file.getName().toLowerCase());
        return ext.isEmpty() ? null : registry.get(ext);
    }

    private static String getExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot >= 0 ? fileName.substring(dot) : "";
    }
}
