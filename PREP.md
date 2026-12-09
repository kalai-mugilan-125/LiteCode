# LiteCode: Architectural & File-by-File Walkthrough (Interview Perspective)

This comprehensive guide analyzes the entire codebase of **LiteCode**—a lightweight, modular, and security-hardened code editor built with **Java 21 LTS**, **JavaFX 21**, and **RichTextFX**. It breaks down the internal flow, design patterns, security mechanisms, concurrency model, and key interview questions.

---

## 1. High-Level Architecture Overview

LiteCode is engineered with strict separation of concerns, decoupling the presentation layer from the execution engine, security layer, and domain models using the **EventBus (Publish/Subscribe)**, **Strategy**, **Observer**, and **Model-View-Controller (MVC)** design patterns.

```mermaid
graph TD
    subgraph Presentation_Layer ["Presentation Layer (JavaFX / RichTextFX)"]
        App["App.java / Main.java"]
        ML["MainLayout.java"]
        ETP["EditorTabPane.java"]
        FTP["FileTreePanel.java"]
        TP["TerminalPanel.java"]
        SB["StatusBar.java"]
        WV["WelcomeView.java"]
        TM["ThemeManager.java"]
    end

    subgraph Core_Layer ["Core Domain & Event Infrastructure"]
        EC["EditorContext.java (Singleton / DI Root)"]
        EB["EventBus.java (Thread-Safe Pub/Sub)"]
        EE["EditorEvent.java (Typed Event Enums)"]
        FEM["FileEditorModel.java (Pure Data Model)"]
    end

    subgraph Security_Layer ["Security & Sandbox Layer"]
        CG["ClipboardGuard.java (Anti-External Paste)"]
        SFS["SecureFileSystem.java (Interface)"]
        SBFS["SandboxedFileSystem.java (Atomic I/O & Jail)"]
        FP["FilePermission.java / SecurityViolationException.java"]
    end

    subgraph Execution_Layer ["CLI Execution Engine (Strategy Pattern)"]
        PR["ProcessRunner.java (Async CompletableFuture Engine)"]
        ES["<<ExecutionStrategy>> Interface"]
        CES["CliExecutionStrategy.java"]
        ST["ShellType.java (PowerShell / CMD / Bash)"]
        LCM["LanguageCommandMap.java (Config & JSON Overrides)"]
    end

    %% Wiring
    App --> EC
    App --> ML
    ML --> ETP
    ML --> FTP
    ML --> TP
    ML --> SB
    ML --> TM
    ETP --> FEM
    ETP --> CG
    ETP --> SBFS
    FTP --> SBFS
    TP --> PR
    PR --> CES
    CES -.-> ES
    CES --> ST
    PR --> LCM
    EC --> EB
    EC --> SBFS
    EC --> PR
    EC --> LCM
```

---

## 2. File-by-File Technical Walkthrough

### 2.1 Application Entry & Bootstrapping
* **[`Main.java`](src/main/java/com/editor/Main.java)**
  * **Role**: The JVM launch gatekeeper.
  * **Internal Operation**: Calls `App.main(args)`.
  * **Interview Value**: *Why do we need a separate `Main` class that does not extend `javafx.application.Application`?* When packaging an application into an executable fat/uber JAR without modular JavaFX runtime dependencies on the module path, Java's launcher inspects the main class. If it extends `Application`, it throws an error complaining that "JavaFX runtime components are missing". Having a standard static main class bypasses this check.

* **[`App.java`](src/main/java/com/editor/App.java)**
  * **Role**: Primary JavaFX Application lifecycle manager.
  * **Internal Operation**:
    1. Resolves `workspaceRoot` from `user.dir` (`Path.of(System.getProperty("user.dir")).toAbsolutePath().normalize()`).
    2. Initializes `EditorContext`.
    3. Builds `MainLayout` and applies user themes via `ThemeManager`.
    4. Registers window close handlers (`primaryStage.setOnCloseRequest`) to guarantee cleanup of active child processes.

---

### 2.2 Core State & Event Infrastructure
* **[`EditorContext.java`](src/main/java/com/editor/core/EditorContext.java)**
  * **Role**: Thread-safe Dependency Injection (DI) Root and Service Locator.
  * **Internal Operation**: Holds singleton instances of `EventBus`, `SecureFileSystem`, `ProcessRunner`, and `LanguageCommandMap`. Uses `volatile` and synchronized initialization to guarantee safe double-checked instantiation.
  * **Design Pattern**: **Singleton** & **Service Locator / Dependency Container**.

* **[`EventBus.java`](src/main/java/com/editor/core/EventBus.java)**
  * **Role**: Decoupled, asynchronous pub/sub messaging engine.
  * **Internal Operation**:
    * Stores subscriptions in `ConcurrentHashMap<EditorEvent, CopyOnWriteArrayList<Consumer<Object>>>`.
    * Solves thread contention and concurrent modifications (e.g. subscribing/unsubscribing inside a callback) using `CopyOnWriteArrayList`.
    * **Thread Marshalling**: When an event is published from background threads (like file listeners or CLI output stream readers), it checks `Platform.isFxApplicationThread()`. If false, it wraps delivery in `Platform.runLater()`.
  * **Design Pattern**: **Observer / Publish-Subscribe**.

* **[`EditorEvent.java`](src/main/java/com/editor/core/EditorEvent.java)**
  * **Role**: Type-safe event catalog.
  * **Internal Operation**: Strongly typed enum (`FILE_OPENED`, `FILE_SAVED`, `CURSOR_MOVED`, `DIRTY_STATE_CHANGED`, etc.) where each entry records its expected `payloadType` (`Class<?>`), eliminating runtime casting surprises.

* **[`FileEditorModel.java`](src/main/java/com/editor/model/FileEditorModel.java)**
  * **Role**: Pure domain representation of an open file buffer (Zero UI coupling).
  * **Internal Operation**:
    * Stores `filePath`, `displayName`, `content`, and `savedContent`.
    * Computes dirty state via `!this.content.equals(this.savedContent)` without running heavy text diffs.
    * Appends `*` dirty flag to `getTabLabel()`.

---

### 2.3 Security & Sandboxing Engine
* **[`ClipboardGuard.java`](src/main/java/com/editor/security/ClipboardGuard.java)**
  * **Role**: Anti-plagiarism & exam sandbox security.
  * **Internal Operation**:
    * Intercepts `Ctrl+C` and `Ctrl+X` inside `EditorTabPane` and saves the copied string to `lastInternalCopiedText`.
    * When `Ctrl+V` or context menu "Paste" is executed, `isPasteAllowed` verifies if the clipboard text matches `lastInternalCopiedText`.
    * If external text (from ChatGPT, web browser, Discord, etc.) is detected, the event is consumed (`event.consume()`), preventing paste and triggering an alert dialog.

* **[`SecureFileSystem.java`](src/main/java/com/editor/security/SecureFileSystem.java) & [`SandboxedFileSystem.java`](src/main/java/com/editor/security/SandboxedFileSystem.java)**
  * **Role**: File I/O containment and fault-tolerant atomic persistence.
  * **Key Security Defenses**:
    1. **Path Traversal Defense**: Normalizes every input path with `.toAbsolutePath().normalize()` and validates that it begins with `workspaceRoot`. Throws `SecurityViolationException` if a path attempts `../../` escapes.
    2. **Atomic Writes**: Instead of writing directly to the source file, `writeFileAtomic` writes to a sibling temporary file `.tmp_<uuid>_<filename>` using `StandardOpenOption.SYNC`. Once flushed, it performs an atomic swap with `StandardCopyOption.ATOMIC_MOVE`. If an OS or power failure occurs mid-write, the existing file remains uncorrupted.
    3. **Fallback handling**: Catches `AtomicMoveNotSupportedException` (cross-drive / network mounts) and falls back to `REPLACE_EXISTING`.

---

### 2.4 Asynchronous CLI Execution Engine
* **[`ExecutionStrategy.java`](src/main/java/com/editor/exec/ExecutionStrategy.java) & [`CliExecutionStrategy.java`](src/main/java/com/editor/exec/CliExecutionStrategy.java)**
  * **Role**: Strategy pattern contract decoupling command launching from process management.
  * **Internal Operation**: Sets up `ProcessBuilder` with environment variables, working directory, and arguments determined by `ShellType`. Keeps `stdout` and `stderr` separate (`redirectErrorStream(false)`) so the UI can apply distinct color schemes.

* **[`ShellType.java`](src/main/java/com/editor/exec/ShellType.java)**
  * **Role**: Platform shell abstraction enum (`POWERSHELL`, `CMD`, `BASH`).
  * **Internal Operation**: Provides exact command invocation syntax (e.g. `powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -Command <cmd>` vs `cmd.exe /d /c <cmd>` vs `sh -c <cmd>`).

* **[`ProcessRunner.java`](src/main/java/com/editor/exec/ProcessRunner.java)**
  * **Role**: Non-blocking process manager and I/O streamer.
  * **Internal Operation**:
    * Executes jobs on background worker pools using `CompletableFuture.runAsync()`.
    * Spawns two independent daemon threads to stream `process.getInputStream()` and `process.getErrorStream()` line-by-line via `BufferedReader`.
    * Joins both streams via `CompletableFuture.allOf(stdoutDone, stderrDone).join()` before retrieving `process.waitFor()` exit code.
    * Supports live interactive `stdin` via `sendInput(String)`, flushing bytes directly into the child process's input stream.
    * Terminates stubborn running processes using `process.destroyForcibly()`.

* **[`LanguageCommandMap.java`](src/main/java/com/editor/exec/LanguageCommandMap.java)**
  * **Role**: Compiler/Interpreter configuration registry.
  * **Internal Operation**:
    * Pre-configures 11 languages (Java, Python, C++, C, JS, TS, Rust, Go, Ruby, Shell, Kotlin).
    * Uses a **Fluent Builder** for `CommandConfig`.
    * Centralizes macro variable interpolation:
      * `%FILE%` $\rightarrow$ Absolute file path
      * `%DIR%` $\rightarrow$ Parent directory
      * `%CLASS%` $\rightarrow$ Class name without extension (for Java)
      * `%OUT%` $\rightarrow$ Output executable binary path
    * Dynamically overrides defaults at startup by reading and parsing `languages.json` via Gson.

---

### 2.5 Syntax Highlighting Engine
* **[`SyntaxHighlighter.java`](src/main/java/com/editor/syntax/SyntaxHighlighter.java) & [`UniversalSyntaxHighlighter.java`](src/main/java/com/editor/syntax/UniversalSyntaxHighlighter.java)**
  * **Role**: High-speed, multi-language tokenization producing RichTextFX `StyleSpans<Collection<String>>`.
  * **Internal Operation**:
    * Compiles a single master regular expression using **named capture groups** (`STRING`, `COMMENT`, `ANNOTATION`, `KEYWORD`, `TYPE`, `METHOD`, `NUMBER`, `VARIABLE`, `OPERATOR`, `PAREN`, `BRACE`, `BRACKET`, `SEMICOLON`).
    * **Lexical Precedence**: `STRING` and `COMMENT` tokens are matched first, preventing keywords embedded inside string literals (`"class Example"`) or comments (`// int x = 5;`) from being styled incorrectly.
    * **Thread Safety**: Completely stateless and thread-safe.

---

### 2.6 Presentation & UI Layer
* **[`MainLayout.java`](src/main/java/com/editor/ui/MainLayout.java)**
  * **Role**: Root UI container (`BorderPane`).
  * **Internal Operation**:
    * Assembles `MenuBar` at `TOP`, horizontal/vertical nested `SplitPane` at `CENTER`, and `StatusBar` at `BOTTOM`.
    * Implements chord keyboard input (e.g. VS Code's `Ctrl+K, Ctrl+O` chord with a 2500ms timestamp timeout).

* **[`EditorTabPane.java`](src/main/java/com/editor/ui/EditorTabPane.java)**
  * **Role**: Multi-tab code editor manager.
  * **Internal Operation**:
    * Maps `Tab` instances to `FileEditorModel` in a `LinkedHashMap`.
    * Hosts `CodeArea` inside `VirtualizedScrollPane` (only renders visible lines, conserving memory).
    * **Performance Optimization (Debouncing)**: Connects `codeArea.multiPlainChanges().successionEnds(Duration.ofMillis(60))` to asynchronously compute highlighting only after the user stops typing for 60ms, preventing UI freezes on large files.
    * Blocks drag-and-drop from outside the application (`setOnDragOver(Event::consume)`).

* **[`FileTreePanel.java`](src/main/java/com/editor/ui/FileTreePanel.java)**
  * **Role**: Workspace file explorer.
  * **Internal Operation**:
    * **Lazy Node Population**: Overrides `TreeItem.getChildren()` and caches `isLeaf()`. Sub-folders are only traversed from disk when expanded by the user, saving huge memory on large codebases.
    * Excludes build/version control folders (`.git`, `node_modules`, `target`, `build`, etc.).

* **[`TerminalPanel.java`](src/main/java/com/editor/ui/TerminalPanel.java)**
  * **Role**: Embedded CLI console.
  * **Internal Operation**:
    * Parses ANSI SGR terminal color codes (`\u001B\[(\d*(?:;\d+)*)m`) into colored `Text` nodes.
    * **Capacity Guard (Memory leak prevention)**: When node count exceeds `MAX_OUTPUT_NODES = 4_000`, it removes lines in batches of `TRIM_BATCH = 200` to prevent out-of-memory errors on infinite stdout loops.
    * Maintains command history (`Deque<String>`) navigable via Up/Down arrow keys.

* **[`StatusBar.java`](src/main/java/com/editor/ui/StatusBar.java)**
  * **Role**: Live HUD.
  * **Internal Operation**:
    * Subscribes to `CURSOR_MOVED`, `LANGUAGE_CHANGED`, and `DIRTY_STATE_CHANGED`.
    * Runs an indefinite 2-second JavaFX `Timeline` querying `Runtime.getRuntime()` to display real-time heap usage in MB.

* **[`ThemeManager.java`](src/main/java/com/editor/ui/ThemeManager.java)**
  * **Role**: Theme controller persisting user preferences via `java.util.prefs.Preferences`.
  * **Internal Operation**: Swaps stylesheet URLs (`/css/dark-theme.css` and `/css/light-theme.css`) without needing to recreate or redraw JavaFX nodes.

---

## 3. Key Internal Lifecycles (Sequence Traces)

### 3.1 Code Execution Flow (`F5` Pressed)

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant ML as MainLayout
    participant TP as TerminalPanel
    participant ETP as EditorTabPane
    participant PR as ProcessRunner
    participant CES as CliExecutionStrategy
    participant OS as OS Native Process

    User->>ML: Press F5
    ML->>TP: runActiveFile()
    TP->>ETP: getActiveFilePath()
    ETP-->>TP: Path (e.g. App.java)
    TP->>PR: runCommand(command, workingDir)
    PR->>CES: execute(cmd, dir)
    CES->>OS: ProcessBuilder.start()
    OS-->>CES: Process Handle
    CES-->>PR: Process Handle
    PR->>PR: Launch CompletableFuture threads for stdout & stderr
    OS-->>PR: Stream output chunks
    PR->>TP: Platform.runLater(emit lines to TextFlow)
    TP-->>User: Display colored output & auto-scroll
```

---

### 3.2 Anti-Cheat External Paste Interception

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant ETP as EditorTabPane
    participant CG as ClipboardGuard
    participant SC as System Clipboard
    participant UI as Alert Dialog

    rect rgb(35, 45, 60)
    Note over User,SC: Scenario 1: Internal Copy within Editor
    User->>ETP: Ctrl + C / Ctrl + X
    ETP->>CG: recordInternalCopy(selectedText)
    CG-->>CG: Cache lastInternalCopiedText
    ETP->>SC: Push to OS Clipboard
    end

    rect rgb(60, 35, 40)
    Note over User,UI: Scenario 2: External Paste Attempt (e.g. from Browser)
    User->>ETP: Ctrl + V
    ETP->>SC: Read system clipboard text
    SC-->>ETP: Text from external app
    ETP->>CG: isPasteAllowed(clipboardText)
    CG-->>ETP: false (mismatch with internal copy)
    ETP->>ETP: event.consume() (blocks insert)
    ETP->>UI: showPasteBlockedWarning()
    UI-->>User: "Security Restriction: External Paste Blocked"
    end
```

---

## 4. Top 15 Interview Questions & Architectural Deep Dive

### Q1: What architectural patterns are used in LiteCode?
> **Answer**:
> - **Observer / Pub-Sub (`EventBus`)**: Decouples UI components (`StatusBar`, `FileTreePanel`, `EditorTabPane`) from state changes without direct cross-references.
> - **Strategy Pattern (`ExecutionStrategy`)**: Isolates command process execution mechanics from `ProcessRunner`, allowing shells (`ShellType`) or mock test runners to be swapped effortlessly.
> - **Model-View-Controller (MVC)**: `FileEditorModel` (Model) holds buffer state, `CodeArea`/`Tab` (View) renders it, and `EditorTabPane` (Controller) manages interactions.
> - **Singleton / Service Locator (`EditorContext`)**: Acts as the central DI registry for thread-safe services.
> - **Builder Pattern (`LanguageCommandMap.CommandConfig.Builder`)**: Enforces immutability for language execution configurations.

### Q2: Why is `Main.java` separate from `App.java`?
> **Answer**:
> In non-modular Java applications packaged into an executable uber-JAR, the JVM launcher checks if the entry point class extends `javafx.application.Application`. If it does, the launcher requires JavaFX modules to be present on the module path and aborts with `"Error: JavaFX runtime components are missing"`. Having a standalone `Main` class that delegates to `App.main(args)` bypasses this launcher check, allowing JavaFX to boot from a fat JAR.

### Q3: How is thread safety ensured between background CLI processes and the JavaFX UI?
> **Answer**:
> JavaFX has a single-threaded UI model (**JavaFX Application Thread**). Modifying UI nodes from background threads throws `IllegalStateException`. LiteCode solves this in two layers:
> 1. In `EventBus.publish()`, it verifies `Platform.isFxApplicationThread()`. If called from a background thread, it wraps delivery in `Platform.runLater()`.
> 2. In `ProcessRunner`, background streams reading `stdout` and `stderr` deliver output via an `emit()` helper that guarantees dispatch on `Platform.runLater()`.

### Q4: How does the file system prevent path traversal attacks?
> **Answer**:
> In `SandboxedFileSystem.resolveSafe()`, any incoming path is converted into an absolute normalized path (`toAbsolutePath().normalize()`). It then checks `normalized.startsWith(workspaceRoot)`. Any attempts to use `../` or relative segments to escape the workspace boundary fail the prefix check and immediately throw `SecurityViolationException`.

### Q5: How does LiteCode achieve crash-resilient atomic file writing?
> **Answer**:
> In `SandboxedFileSystem.writeFileAtomic()`:
> 1. Content is written to a unique hidden sibling temporary file (`.tmp_<uuid>_<filename>`) using `StandardOpenOption.SYNC`.
> 2. `StandardCopyOption.ATOMIC_MOVE` replaces the target file atomically at the OS file system level.
> 3. If a sudden crash or power outage occurs during the write, the target file remains completely intact and uncorrupted.

### Q6: How does the editor avoid UI freezing when typing in large files?
> **Answer**:
> In `EditorTabPane`, syntax highlighting is not triggered on every keystroke. Instead, it uses **debouncing** via RichTextFX:
> ```java
> codeArea.multiPlainChanges()
>     .successionEnds(Duration.ofMillis(60))
>     .subscribe(...)
> ```
> Tokenization is only calculated after the user stops typing for 60 milliseconds. Furthermore, `VirtualizedScrollPane` only renders DOM/text nodes for lines currently visible in the viewport.

### Q7: Explain how the Universal Syntax Highlighter works. Why do Strings and Comments come first?
> **Answer**:
> `UniversalSyntaxHighlighter` tokenizes text using a single compiled regex containing named capture groups. Lexical order in regular expression alternation (`|`) dictates precedence:
> If `KEYWORD` came before `STRING`, the word `class` inside `"This is a class"` would be tokenized as a keyword rather than a string. Placing `STRING` and `COMMENT` first consumes those characters as literals before keyword patterns are tested.

### Q8: How is the file tree optimized for large repositories?
> **Answer**:
> `FileTreePanel` avoids walking the disk recursively at launch. It creates lazy `TreeItem<Path>` instances where `getChildren()` is overridden to read children from disk **only upon first user expansion**. Additionally, it caches `isLeaf() = !Files.isDirectory(path)` to prevent unnecessary I/O checks during scrolling.

### Q9: How does LiteCode prevent memory leaks from long-running terminal output?
> **Answer**:
> If an application enters an infinite print loop (e.g. `while(true) println("leak");`), the JavaFX scene graph would eventually run out of memory trying to retain millions of `Text` nodes. In `TerminalPanel`, a **Capacity Guard** (`MAX_OUTPUT_NODES = 4_000`) monitors child nodes. When the threshold is exceeded, it drops the oldest 200 nodes in batches (`TRIM_BATCH`), bounding memory consumption.

### Q10: How does the ClipboardGuard work and can it be bypassed?
> **Answer**:
> It records the text copied/cut within LiteCode into an internal variable `lastInternalCopiedText`. On paste (`Ctrl+V` or context menu), it compares the clipboard string against this variable. If they do not match, the paste event is consumed (`event.consume()`). While OS-level keystroke injection or automation tools could theoretically simulate manual typing, standard application-level pasting from external apps (browsers, IDEs, chat windows) is completely prevented.

### Q11: Why is `ConcurrentHashMap` combined with `CopyOnWriteArrayList` in `EventBus`?
> **Answer**:
> - `ConcurrentHashMap` ensures thread-safe lookup when subscribing, unsubscribing, or publishing events concurrently.
> - `CopyOnWriteArrayList` guarantees that iterating over listeners during `publish()` is safe from `ConcurrentModificationException`, even if an event listener subscribes or unsubscribes another listener mid-execution.

### Q12: How are interactive programs (like `Scanner(System.in)` or `input()`) supported in the embedded terminal?
> **Answer**:
> In `ProcessRunner`, when a process is spawned, its `process.getOutputStream()` is stored as `stdinStream`. When the user types into the terminal input field and presses Enter, `ProcessRunner.sendInput(text)` writes the bytes followed by a newline `\n` into this stream and flushes it immediately, allowing two-way interactive CLI execution.

### Q13: How does dynamic language configuration work?
> **Answer**:
> `LanguageCommandMap` stores language definitions in a registry. During startup, it loads built-in defaults (Java, Python, C++, etc.) and then parses an external `languages.json` file using Gson. User or project-specific compiler flags or custom runtime environments can override defaults without recompiling the Java code.

### Q14: How does theme switching work without reloading the scene?
> **Answer**:
> JavaFX allows live CSS manipulation. `ThemeManager.applyTheme()` clears `scene.getStylesheets()` and adds the new theme CSS URL (`/css/dark-theme.css` or `/css/light-theme.css`). The JavaFX CSS engine automatically re-evaluates all style classes on existing scene graph nodes without requiring node destruction or window reload.

### Q15: How does the application guarantee no orphan background processes are left running on exit?
> **Answer**:
> In `App.java`, `primaryStage.setOnCloseRequest` and `stop()` invoke `mainLayout.shutdown()`, which in turn triggers `EditorContext.shutdown()`. This calls `processRunner.stop()`, which invokes `process.destroyForcibly()`, ensuring any running child compiler or program process is killed when the user closes the window.

---

## 5. Summary Cheat Sheet for Interview Preparation

| Feature | Key Class | Design Pattern / Technique | Key Benefit |
| :--- | :--- | :--- | :--- |
| **Bootstrapping** | `Main.java` | Class Delegation | Bypasses JavaFX fat JAR module launcher restrictions |
| **Event Routing** | `EventBus.java` | Pub/Sub (Observer) | Decouples components; marshals to FX thread via `runLater` |
| **File Sandbox** | `SandboxedFileSystem.java` | Path Normalization & Jail | Prevents path traversal (`../../`) and jailbreak |
| **Atomic File I/O** | `SandboxedFileSystem.java` | Temp-file + Atomic Move | Zero file corruption on power loss or app crash |
| **Plagiarism Defense** | `ClipboardGuard.java` | Event Interception | Prevents pasting from external web browsers / AI tools |
| **CLI Execution** | `ProcessRunner.java` | Strategy Pattern (`ShellType`) | Non-blocking async streams (`CompletableFuture`) + live `stdin` |
| **Command Config** | `LanguageCommandMap.java` | Builder & JSON Mapping | Extensible language execution without recompilation |
| **Syntax Highlighting** | `UniversalSyntaxHighlighter.java` | Single-pass Named Regex | Stateless, thread-safe, 60ms debounced highlighting |
| **File Explorer** | `FileTreePanel.java` | Lazy Loading (`TreeItem`) | Instant startup; minimal memory footprint |
| **Terminal Output** | `TerminalPanel.java` | Capacity Guard & ANSI parser | Eliminates UI OOM errors from high-throughput stdout |
