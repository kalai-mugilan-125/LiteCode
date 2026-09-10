# JavaFX Code Editor
## System Design & Workflow Tracker
**Windows · Java 21 LTS · JavaFX 21 · RichTextFX · Maven**

### PROJECT STATUS TRACKER

## Project overview
This document tracks the full system design and build workflow for a lightweight Java-based code editor built with JavaFX 21 and RichTextFX on Windows. It is a living checklist — update the Status column in each checkpoint table as you progress through each phase.

## Why JavaFX over Swing or LWJGL
* JavaFX has a hardware-accelerated render pipeline (Prism → OpenGL/DirectX) — no software fallback by default
* RichTextFX gives you syntax highlighting, line numbers, and code folding without writing a custom text engine
* CSS-based theming: change the entire editor look by swapping one .css file
* Scene Builder for rapid UI prototyping
* Better multi-tab and docking support than Swing out of the box

## Architecture summary
* **UI layer** — JavaFX Stage/Scene, TabPane for multi-tab, SplitPane for panels
* **Editor component** — RichTextFX CodeArea with syntax highlighting via regex or Antlr
* **Execution layer** — ProcessBuilder (Windows-safe) with async stdout/stderr streaming via CompletableFuture
* **File system layer** — `java.nio.file.Path` + WatchService for file tree live refresh
* **Git integration** — JGit library or ProcessBuilder shelling to `git.exe`

## Memory targets (Windows, JVM included)
| Component | Min (MB) | Max (MB) | Type |
|---|---|---|---|
| JVM baseline (Java 21, G1GC) | 60 | 120 | Fixed — unavoidable floor |
| JavaFX scene graph + Prism renderer | 30 | 60 | Fixed |
| RichTextFX CodeArea (per tab) | 5 | 15 | Per open tab |
| Syntax highlight model (per language) | 2 | 8 | Per language loaded |
| File tree (NIO directory walk) | 3 | 10 | Scales with project size |
| Terminal output (StringBuilder, capped) | 2 | 8 | Capped at 10 000 lines |
| Find & replace index | 1 | 5 | Per project |
| JGit diff engine | 10 | 30 | While diff is active |
| Code minimap (canvas snapshot) | 4 | 10 | Per visible tab |
| **TOTAL (5 tabs, full features)** | **117** | **266** | **Realistic active session** |

*Comparison: VSCode idle (no extensions) = 400–600 MB on Windows. Your JavaFX editor targets roughly 2–3× less memory. Your C++ ImGui plan targets 5–8× less — Java is the middle ground.*

## PHASE 1: Environment & project setup

### 1.1 Prerequisites
* Install Java 21 LTS (Eclipse Temurin or Oracle JDK) — add `JAVA_HOME` to system environment
* Install Maven 3.9+ — add to PATH
* Install IntelliJ IDEA (recommended) or VS Code with Extension Pack for Java
* Install Scene Builder 21 (optional — for FXML visual editing)
* Install Git for Windows — required for JGit and shell-based git integration

### 1.2 Project structure (Maven)
* `pom.xml` — root Maven descriptor with JavaFX and RichTextFX dependencies
* `src/main/java/com/editor/App.java` — JavaFX Application entry point
* `src/main/java/com/editor/ui/` — EditorTabPane, FileTreePanel, TerminalPanel
* `src/main/java/com/editor/exec/` — ProcessRunner, OutputStreamer
* `src/main/java/com/editor/syntax/` — SyntaxHighlighter per language
* `src/main/java/com/editor/git/` — GitDiffPanel, JGit wrapper
* `src/main/resources/css/` — editor.css, dark-theme.css
* `src/main/resources/fxml/` — MainLayout.fxml (optional)

### 1.3 Core Maven dependencies
| Library | Version | Purpose | Add via |
|---|---|---|---|
| javafx-controls | 21.0.x | Scene graph, Stage, controls | org.openjfx via pom.xml |
| javafx-fxml | 21.0.x | FXML layout support | org.openjfx via pom.xml |
| richtextfx | 0.11.x | Syntax-aware code editor | org.fxmisc.richtext |
| jgit | 6.x | Git operations (diff, status) | org.eclipse.jgit |
| controlsfx | 11.x | Extra UI controls (notifications) | org.controlsfx |
| junit-jupiter | 5.x | Unit testing | test scope |

### 1.4 Maven JavaFX plugin config (pom.xml essentials)
* Add `javafx-maven-plugin 0.0.8` — enables `mvn javafx:run`
* Set `mainClass` to `com.editor/com.editor.App`
* Add `--add-opens` JVM flags for JavaFX reflection access on Java 21
* Set source/target to 21 in `maven-compiler-plugin`
* Use `maven-shade-plugin` or `jlink` for producing a self-contained `.exe`

### Phase 1 checkpoints
| Checkpoint | What to test | Expected result | Status |
|---|---|---|---|
| Maven build succeeds | `mvn clean compile` | BUILD SUCCESS, zero errors | ☐ Not started |
| JavaFX window opens | `mvn javafx:run` | Blank Stage appears on screen | ☐ Not started |
| RichTextFX CodeArea renders | Add CodeArea to scene, run | Editable text area appears | ☐ Not started |
| No JAVA_HOME errors | Run from cmd.exe (not IDE) | App starts without env errors | ☐ Not started |
| JAR packages cleanly | `mvn package` | Fat JAR runs with java -jar | ☐ Not started |
| Build time under 30s (clean) | Time `mvn clean package` | < 30 seconds on your machine | ☐ Not started |

## PHASE 2: Core architecture & systems

### 2.1 JavaFX application entry point
* Extend `javafx.application.Application`, override `start(Stage primaryStage)`
* Load main layout: either `new MainLayout()` (Java) or `FXMLLoader.load(fxml)`
* Set stage title, minimum size (1024×700), `show()`
* Override `stop()` — shut down ExecutorService and close ProcessBuilder processes here
* Use `Platform.runLater()` any time you touch UI from a non-JavaFX thread

### 2.2 Editor panel (RichTextFX CodeArea)
* Instantiate `CodeArea` — it is a VirtualizedScrollPane-wrapped control
* Apply syntax highlighting via `computeHighlighting()` returning `StyleSpans<Collection<String>>`
* Use `Executors.newSingleThreadExecutor() + cleanupWhenDone()` to compute highlights off the FX thread
* Map CSS classes to colors in `editor.css`: `.keyword { -fx-fill: #569cd6; }`
* Enable line numbers: wrap CodeArea in `LineNumberFactory.get(codeArea)`
* Enable bracket matching and auto-indent via `codeArea.plainTextChanges()` subscription

### 2.3 Async execution layer
* Use `ProcessBuilder` — Windows-safe, no popen, no cmd flash
* Set `ProcessBuilder.redirectErrorStream(false)` to capture stdout and stderr separately
* Start async read with `CompletableFuture.supplyAsync(() -> readStream(...), executor)`
* Push each line to output queue via `Platform.runLater(() -> terminalPanel.append(line))`
* Store Process reference — call `process.destroyForcibly()` in `stop()` and Stop button handler
* Never block the JavaFX Application Thread — all process I/O must run on executor threads

### 2.4 Thread model
* **JavaFX Application Thread (JAT)** — all UI reads and writes
* **HighlightExecutor** (single thread) — syntax highlight computation only
* **ProcessExecutor** (cached thread pool) — stdout reader, stderr reader, process waiter
* **WatchServiceThread** (daemon) — file system change notifications
* **Rule:** JAT never blocks. Executor threads never touch UI nodes directly.

### Phase 2 checkpoints
| Checkpoint | What to test | Expected result | Status |
|---|---|---|---|
| 60 FPS render at idle | JavaFX AnimationTimer FPS counter | Steady 60 FPS (VSync) | ☐ Not started |
| Syntax highlighting fires async | Type rapidly, watch for JAT freeze | No stutter, highlight catches up | ☐ Not started |
| Line numbers render correctly | Open a 200-line file | Numbers align with each line | ☐ Not started |
| ProcessBuilder no cmd flash | Run a Python script | No black cmd window appears | ☐ Not started |
| Platform.runLater used correctly | Run with `-Djavafx.verbose=true` | No thread violation exceptions | ☐ Not started |
| stop() kills child process | Start long run, close window | No orphan in Task Manager | ☐ Not started |
| Idle CPU below 3% | Leave editor open, check Task Manager | CPU stays at or below 3% | ☐ Not started |

## PHASE 3: Compilation pipeline & execution

### 3.1 Language command map
* Store as `Map<String, List<String>>` — each entry is a ProcessBuilder command list (no shell injection risk)
* Python → `List.of("python", "%FILE%")`
* Java → `List.of("javac", "%FILE%")` then `List.of("java", "-cp", "%DIR%", "%CLASS%")`
* C++ → `List.of("g++", "%FILE%", "-o", "%OUT%")` then `List.of("%OUT%")`
* JavaScript → `List.of("node", "%FILE%")`
* Load from `languages.json` at startup so users can extend without recompiling

### 3.2 File lifecycle (Windows + NIO)
* On Run: call `codeArea.getText()` to get current buffer
* Write to `Files.writeString(tempPath, content, StandardCharsets.UTF_8)`
* Temp path: `Files.createTempFile("_javaeditor_", "." + ext)`
* Set ProcessBuilder working directory: `pb.directory(projectDir.toFile())`
* After process exits: `Files.deleteIfExists(tempPath)` in `CompletableFuture.thenRun()`
* Always normalise line endings: `content.replace("\r\n", "\n")` before writing

### 3.3 Terminal output streaming
* Read stdout and stderr in separate CompletableFuture threads — never the same thread
* Use `BufferedReader.lines().forEach()` to iterate output lines
* Each line: `Platform.runLater(() -> appendToTerminal(line))`
* Cap terminal content at 10 000 lines using a bounded deque — drop oldest when exceeded
* Auto-scroll: `terminalArea.scrollYToPixel(Double.MAX_VALUE)` after each append, guarded by isAtBottom flag
* Colour stderr red in terminal: wrap in Text node with red fill, add to TextFlow

### Phase 3 checkpoints
| Checkpoint | What to test | Expected result | Status |
|---|---|---|---|
| Python runs and shows output | Run hello_world.py | Output in terminal panel | ☐ Not started |
| Java compiles and runs | Run Hello.java | Compile then run output shown | ☐ Not started |
| Temp file deleted after run | Check %TEMP% after run | No _javaeditor_* files remain | ☐ Not started |
| Stderr shown in red | Run script with syntax error | Error text appears in red | ☐ Not started |
| Long output auto-scrolls | Print 1 000 lines | Terminal follows to bottom | ☐ Not started |
| 10k line cap holds | Print 15 000 lines, check RAM | RAM stays flat, no crash | ☐ Not started |
| Working dir set correctly | Script reads a local file | File found relative to script | ☐ Not started |
| Stop button kills process | Start infinite loop, click Stop | Process gone from Task Manager | ☐ Not started |

## PHASE 4: VSCode-equivalent features

### 4.1 Multi-tab editing
* Use `TabPane` with Tab per open file — `Tab.setText()` shows filename
* Each Tab holds a `VirtualizedScrollPane<CodeArea>` as its content
* Track dirty state: subscribe to `codeArea.textProperty()` changes, set tab label to filename + "*"
* Ctrl+S: `Files.writeString(currentFilePath, codeArea.getText())` then clear dirty flag
* Close tab: check dirty, show `Alert(CONFIRMATION)` if unsaved, then `tab.getTabPane().getTabs().remove(tab)`
* Restore last session: save open paths to `prefs.json` on exit, reopen on launch

### 4.2 File tree panel
* Use `TreeView<Path>` — root node is the project directory
* Populate with `Files.walk()` on a background thread, push results via `Platform.runLater()`
* Use `WatchService` on a daemon thread to detect file changes — refresh affected subtree only
* Exclude `.git/`, `target/`, `__pycache__/` using `Files.walk` with a filter
* Double-click leaf node: open file in new tab or switch to existing tab if already open
* Right-click context menu: New File, Rename, Delete — all via Files API

### 4.3 Syntax highlighting architecture
* Define `SyntaxHighlighter` interface: `StyleSpans<Collection<String>> compute(String text)`
* Implement `PythonHighlighter`, `JavaHighlighter`, `CppHighlighter`, `JSHighlighter` using Pattern + Matcher
* For larger files (>500 lines): use Antlr4 grammar for accurate highlighting (add antlr4-runtime dep)
* Detect language from file extension in a `Map<String, SyntaxHighlighter>`
* All computation runs on HighlightExecutor — result applied via `codeArea.setStyleSpans(0, spans)` on JAT

### 4.4 Find & replace
* Implement as a slide-in HBox at the top of the editor panel
* Toggle with Ctrl+F (find) and Ctrl+H (replace)
* Search: `codeArea.getText().indexOf()` in a loop — collect all match positions
* Highlight matches: `codeArea.setStyle(start, end, Collections.singleton("search-match"))`
* Navigate with F3 (next) and Shift+F3 (previous) — scroll to match via `codeArea.showParagraphAtTop()`
* Replace: `codeArea.replaceText(start, end, replacement)` — undo-safe via CodeArea's built-in undo stack

### 4.5 Git diff panel
* Use JGit: `Git.open(projectDir.toFile())` to open repository
* Run diff: `git.diff().setOldTree(HEAD).setNewTree(workingTree).call()`
* Parse DiffEntry list — split into added, removed, modified hunks
* Render hunks in a read-only CodeArea with green/red line background via CSS
* Trigger on file save — not on every keystroke
* Fallback: ProcessBuilder shelling to `git diff --unified=3 <file>` if JGit is too heavy

### 4.6 Code minimap
* Take a WritableImage snapshot: `codeArea.snapshot(new SnapshotParameters(), null)`
* Scale to minimap width (100px) using ImageView with fitWidth set
* Re-snapshot only when content changes — not every frame
* Overlay a semi-transparent Rectangle showing the current viewport position
* Mouse click on minimap: calculate proportional scroll offset, call `codeArea.scrollYToPixel()`

### 4.7 Settings & themes
* Store settings in a JSON file at `System.getProperty("user.home") + "/.javaeditor/settings.json"`
* Settings: font family, font size, tab size, theme (dark/light), keybindings
* Switch theme at runtime: `scene.getStylesheets().clear()` then `scene.getStylesheets().add(newCss)`
* Font size: `codeArea.setStyle("-fx-font-size: " + size + "px;")`

### Phase 4 checkpoints
| Checkpoint | What to test | Expected result | Status |
|---|---|---|---|
| Multi-tab open/switch works | Open 5 files in tabs | Each tab keeps its own content | ☐ Not started |
| Dirty marker on edit | Type in any tab | * appears in tab label | ☐ Not started |
| Ctrl+S saves to disk | Edit and Ctrl+S, check file | File updated on disk | ☐ Not started |
| File tree live refresh | Create file externally, watch | Tree updates within 2 seconds | ☐ Not started |
| Syntax highlighting (Python) | Open a .py file | Keywords highlighted correctly | ☐ Not started |
| Syntax highlighting (Java) | Open a .java file | Keywords highlighted correctly | ☐ Not started |
| Find highlights all matches | Search a common keyword | All occurrences highlighted | ☐ Not started |
| Replace works correctly | Replace 'foo' with 'bar' | All replacements made, undo works | ☐ Not started |
| Git diff shows correct hunks | Edit tracked file, open diff | Correct +/- lines displayed | ☐ Not started |
| Minimap click scrolls editor | Click minimap near bottom | Editor scrolls to that region | ☐ Not started |
| Theme switch at runtime | Toggle dark/light in settings | Theme changes without restart | ☐ Not started |

## Compatibility testing

### Windows version compatibility
| Test scenario | Tool / method | Pass condition | Notes |
|---|---|---|---|
| Windows 10 (21H2+) | Run JAR on Win10 VM | Launches, renders, no DLL errors | Target minimum |
| Windows 11 | Run on native Win11 machine | Full feature parity with Win10 | Primary dev target |
| Windows Server 2019 | Run on Server VM | JavaFX context created successfully | Optional |
| 32-bit Windows | Attempt with x86 JDK | Expected: unsupported or fail | Drop — Java 21 x86 JDK exists but not worth it |

### JVM & Java version compatibility
| Test scenario | Tool / method | Pass condition | Notes |
|---|---|---|---|
| Java 21 LTS (Temurin) | `mvn javafx:run` on Java 21 | Runs clean, no deprecation warns | Primary — LTS until 2029 |
| Java 17 LTS | Switch JAVA_HOME to 17, run | Builds and runs correctly | Minimum supported — JavaFX 21 needs 17+ |
| Java 23 (latest) | Switch JAVA_HOME to 23, run | Builds and runs correctly | Forward-compat check |
| JRE only (no JDK) | Remove javac, run app | App runs (javac missing = expected) | User must have JDK for Java compilation feature |
| No Java installed | Run on clean machine | Clear error dialog shown | Bundle JRE with jlink for zero-install experience |

### GPU & rendering compatibility
| Test scenario | Tool / method | Pass condition | Notes |
|---|---|---|---|
| Intel iGPU (UHD 620/730) | Run on Intel laptop | 60 FPS, no JavaFX Prism warnings | Most common laptop GPU |
| Nvidia discrete | Run on Nvidia machine | 60 FPS, hardware Prism pipeline | Should work out of the box |
| AMD discrete | Run on AMD machine | 60 FPS, no render artifacts | Test Prism pipeline selection |
| Software rendering forced | Add `-Dprism.order=sw` to JVM | App renders (slow), no crash | Fallback for VMs and RDP |
| Remote Desktop / RDP | Open editor over RDP | Software Prism fallback activates | JavaFX degrades gracefully unlike raw OpenGL |
| 4K / HiDPI display | Run on 150% or 200% scale | Text sharp, no blurry fonts | JavaFX handles DPI scaling automatically |

### Language runtime compatibility
| Test scenario | Tool / method | Pass condition | Notes |
|---|---|---|---|
| Python not in PATH | Remove Python, run .py | Clear error in terminal panel | Never crash — show helpful message |
| Python 3.8 vs 3.12 | Test with both versions | Script runs on both | Do not hardcode 'python3' |
| Node.js not in PATH | Remove Node, run .js | Clear error in terminal panel | Same pattern as Python |
| javac not in PATH | Run only JRE, compile .java | Error: 'javac not found in PATH' | Inform user to install JDK |
| g++ not in PATH | Remove MinGW, compile .cpp | Error: 'g++ not found' | Suggest winlibs or MinGW install link |
| Long PATH (> 8191 chars) | Simulate long PATH on Windows | ProcessBuilder does not fail | ProcessBuilder inherits env — test with edge-case PATH |

### Memory & performance validation
| Test scenario | Tool / method | Pass condition | Notes |
|---|---|---|---|
| JVM idle memory budget | Open editor, wait 60s, Task Manager | Process < 200 MB | Use Process Explorer for accuracy |
| Full feature memory budget | 5 tabs, run code, git diff open | Total process < 300 MB | Compare against VSCode baseline |
| GC pause during typing | Type rapidly for 60 seconds | No visible freeze (pause < 10ms) | Use `-Xlog:gc` to monitor pauses |
| No memory growth over 2 hours | Leave editor open, monitor RAM | RAM stays flat (± 20 MB) | Growth = leak — use VisualVM heap dump |
| Highlight thread starvation | Open a 2 000-line file | Highlights appear within 500ms | Tune executor thread count |
| Frame rate under process load | Run long compile, watch FPS counter | UI holds 60 FPS throughout | ProcessBuilder I/O must never touch JAT |

### Stress & edge case tests
| Test scenario | Tool / method | Pass condition | Notes |
|---|---|---|---|
| Large file (5 MB source) | Open generated 5MB .java file | Editor loads, scroll smooth | CodeArea may need virtualisation check |
| File with CRLF endings | Open Windows-native text file | No `^M` artifacts in editor | Normalise: `text.replace("\r\n","\n")` on load |
| Unicode filename / path | Save to `C:\用户\project\Hello.java` | File written and read correctly | `Files.writeString` handles UTF-8 by default |
| Spaces in project path | Place in `C:\My Projects\app` | ProcessBuilder handles path | Use `List<String>` commands — no shell expansion |
| 50 tabs open simultaneously | Open 50 files via script | No crash, RAM within budget | Check for CodeArea listener leaks on close |
| Rapid Run clicks (10x fast) | Click Run button 10 times fast | Only one process spawned at a time | Disable Run button while process is active |
| File deleted externally | Delete open file from Explorer | Editor shows warning, does not crash | WatchService `ENTRY_DELETE` event handler needed |
| Project with 10 000 files | Open very large monorepo | File tree renders without freeze | Walk tree lazily — expand on demand only |

## Deployment & distribution (Windows)

### Option A — Fat JAR (simplest)
* `mvn package` with maven-shade-plugin produces a single runnable JAR
* User needs Java 21 installed — provide a download link in README
* Run with: `java --module-path <javafx-sdk>/lib --add-modules javafx.controls,javafx.fxml -jar editor.jar`
* Limitation: JavaFX must be on module path — fat JAR alone is not enough for JavaFX 21

### Option B — jlink custom runtime (recommended)
* `jlink` bundles a trimmed JVM + JavaFX modules into a self-contained directory
* Output: `editor-win/` folder with `bin/editor.bat` — no Java install needed on target machine
* Typical size: 60–90 MB for the runtime + your app
* Use `jpackage` to wrap the `jlink` output into a `.msi` or `.exe` Windows installer
* Command: `jpackage --type msi --name JavaEditor --input target/ --main-jar editor.jar`

### Option C — GraalVM native image (advanced)
* Compiles Java to a native Windows `.exe` — sub-second startup, 40–80 MB RAM
* JavaFX native image support via Gluon's substrate — requires significant config
* Not recommended until phases 1–4 are complete and stable

### Deployment checkpoints
| Checkpoint | What to test | Expected result | Status |
|---|---|---|---|
| Fat JAR runs on clean machine | Copy JAR to fresh Win11 VM, run | App starts correctly | ☐ Not started |
| jlink runtime self-contained | Run without Java in PATH | App starts from `bin/editor.bat` | ☐ Not started |
| jpackage .exe installs cleanly | Run generated installer | App installs, shortcut created | ☐ Not started |
| jpackage .exe uninstalls cleanly | Add/Remove Programs uninstall | All files removed, no registry junk | ☐ Not started |
| Installer size reasonable | Check .exe installer file size | Installer < 120 MB | ☐ Not started |

## Status legend & workflow notes

### Checkpoint status codes
* ☐ Not started — task not yet begun
* ⚡ In progress — currently being implemented
* ✓ Passed — checkpoint verified and working
* ✗ Failed — test failed, issue logged below
* ⊘ Skipped — deferred or not applicable to this build

### Recommended build order
1. Phase 1 fully complete before Phase 2 — Maven and JavaFX window must work first
2. Phase 2 thread model validated before Phase 3 — CompletableFuture pattern must be safe
3. Phase 3 execution pipeline stable before Phase 4 — all features depend on code running correctly
4. Phase 4 features individually before compatibility testing — test on clean machines last
5. Deployment only after all compatibility tests pass

### Tools to use during development
* **VisualVM** — heap dump, GC activity, thread states (bundled with JDK or download separately)
* **IntelliJ IDEA Profiler** — CPU and memory timeline during run sessions
* **Process Explorer (Sysinternals)** — accurate single-process RAM reading on Windows
* **ScenicView** — live JavaFX scene graph inspector (invaluable for layout debugging)
* **JFR (Java Flight Recorder):** `-XX:StartFlightRecording` — low-overhead production profiling

### Key Java/Windows gotchas to watch for
* `ProcessBuilder` on Windows: always use `List<String>` commands, never concatenated strings — shell injection and quoting issues
* `Platform.runLater()`: never skip it when updating UI from executor threads — causes silent crashes
* CodeArea listeners: always unsubscribe (`subscription.unsubscribe()`) when closing a tab — prevents memory leaks
* `WatchService`: run on a daemon thread (`thread.setDaemon(true)`) so it does not block JVM shutdown
* JavaFX Software renderer: add `-Dprism.verbose=true` during dev to confirm hardware pipeline is active
* `jpackage` on Windows: requires WiX Toolset 3.x installed for `.msi` generation
* HiDPI: test at 150% and 200% Windows display scaling — JavaFX handles it but custom canvas code may not

---
*Document generated for Panjavan · JavaFX Code Editor project · Windows build · Java 21 LTS*