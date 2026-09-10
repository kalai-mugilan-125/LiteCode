# Implementation Plan: Ultra-Lightweight Cross-Platform Code Editor (No-AI, Zero-Bloat)

**Target Name**: `LiteCode` (or `Antigravity Native CodePad`)  
**Core Principles**: Strict No-AI · Zero-Extension Bloat · Low-Memory Footprint (<80MB RAM) · Cross-Platform (Windows/macOS/Linux) · Integrated Terminal & Execution Control

---

## 1. System Architecture & Tech Stack Selection

To achieve true sub-100MB memory usage, instantaneous startup (<100ms), and native cross-platform execution without Electron or AI background daemons, the primary recommended stack is **C++20 + Dear ImGui (Docking) + OpenGL 3.3 + GLFW + `reproc`**.

### Architecture Overview

```
+-----------------------------------------------------------------------------------+
|                                 LITECODE WINDOW                                  |
+-----------------------------------------------------------------------------------+
| [Activity Bar] [Sidebar: File Tree] | [Tab Bar: main.py * | utils.py | test.cpp]  |
| - Explorer     | > src/             |---------------------------------------------|
| - Search       |   main.py          | 1 | def run_process():                      |
| - Git Diff     |   utils.py         | 2 |     print("Executing...")               |
| - Settings     | > tests/           | 3 |                                         |
|                |   test_main.py     | 4 |                               [Minimap] |
|----------------+--------------------+---------------------------------------------|
| [Terminal & Execution Panel]                                 [▶ Run] [■ Stop] [⚙] |
| $ python src/main.py                                                              |
| Executing...                                                                      |
| [Process finished with exit code 0 in 0.042s]                                     |
|-----------------------------------------------------------------------------------|
| Status: UTF-8 | LF | Spaces: 4 | Python 3.12 | RAM: 54.2 MB | 60 FPS              |
+-----------------------------------------------------------------------------------+
```

### Core Subsystems

1. **Rendering & Windowing Layer**:
   * **GLFW 3.4**: Cross-platform window creation, input handling, and DPI awareness across Win32, Cocoa (macOS), and X11/Wayland (Linux).
   * **OpenGL 3.3 Core Profile**: Hardware-accelerated rendering with low CPU/GPU overhead.
   * **Dear ImGui (Docking Branch)**: Immediate-mode GUI with floating, draggable, snappable panels mimicking VS Code's layout.
2. **Editor & Text Engine**:
   * **ImGuiColorTextEdit** (extended): Multi-tab text buffer supporting syntax highlighting, line numbers, error markers, bracket matching, indentation guides, and undo/redo stacks.
   * **Zero AI / Telemetry**: No network sockets, no background LLM listeners, no IPC extension worker overhead.
3. **Subprocess & Terminal Execution Controller**:
   * **`reproc` / `reproc++`**: Modern, portable C++ subprocess library providing cross-platform async redirection of `stdin`, `stdout`, `stderr`, environment inheritance, and non-blocking I/O.
   * **Execution Manager**: Process state machine (`IDLE`, `RUNNING`, `TERMINATED`, `CRASHED`), execution timer, and process termination (`SIGTERM` $\rightarrow$ `SIGKILL` / `TerminateProcess`).
   * **Configurable `languages.json`**: Decoupled compiler/interpreter runner commands editable by the user.
4. **Filesystem & Git Diff Subsystem**:
   * `std::filesystem` (C++20) for recursive directory indexing.
   * Background file watcher thread (OS-native: `ReadDirectoryChangesW` on Windows, `inotify` on Linux, `kqueue`/`FSEvents` on macOS).
   * Shell-based fast Git diff viewer parsing unified diff hunks (`+` / `-`).

---

## 2. Memory & Performance Budget

| Component | Target Memory (Windows) | Target Memory (Linux/macOS) | Target Latency / Budget |
|---|---|---|---|
| OS Window Context & GPU Driver | 35 – 50 MB | 25 – 40 MB | < 16.6ms (60 FPS VSync) |
| ImGui Context + Render Buffers | 3 – 5 MB | 3 – 5 MB | < 2ms render pass |
| Editor Buffers (5 open files) | 5 – 12 MB | 5 – 12 MB | Zero typing latency (< 1ms) |
| File Tree Cache (1,000 files) | 2 – 5 MB | 2 – 5 MB | Instant background traversal |
| Terminal Output Buffer (10k lines) | 3 – 8 MB | 3 – 8 MB | Circular ring buffer (capped) |
| Subprocess Runner Overhead | 1 – 3 MB | 1 – 3 MB | Non-blocking async pipes |
| **TOTAL ACTIVE FOOTPRINT** | **50 – 85 MB** | **40 – 75 MB** | **Instant startup (< 100ms)** |

*(Comparison: Stock VS Code sits at 450 MB – 1.2 GB RAM with extension host and AI telemetry enabled).*

---

## 3. Phase-by-Phase Implementation Roadmap

### Phase 1: Environment & Toolchain Foundation
- [ ] Set up root `CMakeLists.txt` supporting MSVC, GCC, and Clang on C++20.
- [ ] Configure `vcpkg` or CMake `FetchContent` dependencies:
  * `glfw3` (Windowing and event loop)
  * `glad` (OpenGL 3.3 function loader)
  * `imgui` (`docking` branch with GLFW/OpenGL3 backends)
  * `reproc++` (Cross-platform process execution)
- [ ] Implement application entry point `src/main.cpp` with 60 FPS VSync loop and `glfwWaitEventsTimeout(0.016)` to guarantee < 2% idle CPU usage.
- [ ] Verify build and launch across target OS environments.

### Phase 2: VS Code-Like UI Layout & Docking Engine
- [ ] Implement root `ImGui::DockSpaceOverViewport()` enabling dockable panel arrangements.
- [ ] Create core UI panels:
  * **Activity Bar** (Left vertical strip with icons: Explorer, Search, Run, Settings).
  * **Sidebar (File Explorer)** (`src/ui/FileTreePanel.hpp`).
  * **Editor Center Stage (Tab Bar)** (`src/ui/EditorPanel.hpp`).
  * **Bottom Panel (Terminal & Output)** (`src/ui/TerminalPanel.hpp`).
  * **Status Bar** (Bottom horizontal strip displaying encoding, language, cursor line/col, RAM usage, FPS).
- [ ] Implement layout persistence (`imgui.ini`) so window positions and panel sizes are saved across sessions.

### Phase 3: Multi-Language Editor & Syntax Engine (Strictly No-AI)
- [ ] Integrate and extend `ImGuiColorTextEdit`:
  * Add built-in syntax definitions: Python, C/C++, Java, JavaScript, TypeScript, Rust, Go, HTML/CSS, JSON, Markdown.
  * Implement auto-indentation and bracket closing `()`, `{}`, `[]`, `""`, `''`.
  * Implement line numbers, current line highlighting, and error marker lines.
- [ ] Multi-Tab Buffer Management:
  * Structure `EditorTab` with file path, dirty state marker (`*`), text buffer, and undo history.
  * Handle shortcuts: `Ctrl+N` (New File), `Ctrl+O` (Open), `Ctrl+S` (Save), `Ctrl+W` (Close Tab).
- [ ] Find & Replace:
  * Fast string search across active buffer with case-sensitivity and regex options.
  * Highlight all matches and jump to next/previous (`F3` / `Shift+F3`).

### Phase 4: Subprocess Execution Engine & Terminal Output Panel
- [ ] Implement `src/exec/ProcessRunner.hpp` wrapping `reproc++`:
  * Non-blocking background worker thread reading `stdout` and `stderr` asynchronously.
  * Safe process termination (`Stop` $\rightarrow$ Graceful `SIGTERM` / `WM_CLOSE`, followed by `SIGKILL` / `TerminateProcess` if non-responsive).
- [ ] Terminal Output View:
  * Scrollable terminal area with ANSI color parsing (red for `stderr`, green for success, cyan for commands).
  * Circular line buffer capped at 10,000 lines to prevent memory leaks during infinite loops.
  * Auto-scrolling to bottom on new output (with manual scroll lock when user scrolls up).
- [ ] External `languages.json` Command Map:
  ```json
  {
    "python": { "extensions": [".py"], "command": "python \"%FILE%\"" },
    "cpp": { "extensions": [".cpp", ".cc"], "command": "g++ \"%FILE%\" -o \"%OUT%\" && \"%OUT%\"" },
    "c": { "extensions": [".c"], "command": "gcc \"%FILE%\" -o \"%OUT%\" && \"%OUT%\"" },
    "javascript": { "extensions": [".js"], "command": "node \"%FILE%\"" },
    "java": { "extensions": [".java"], "command": "javac \"%FILE%\" && java -cp \"%DIR%\" \"%CLASS%\"" },
    "rust": { "extensions": [".rs"], "command": "rustc \"%FILE%\" -o \"%OUT%\" && \"%OUT%\"" },
    "go": { "extensions": [".go"], "command": "go run \"%FILE%\"" }
  }
  ```

### Phase 5: Workspace File Explorer & Live Watcher
- [ ] Recursive folder tree walking with `std::filesystem`.
- [ ] Ignore list filtering (`.git`, `node_modules`, `build`, `target`, `__pycache__`, `.venv`).
- [ ] Context menu on file tree nodes (New File, New Folder, Rename, Delete, Reveal in File Manager).
- [ ] Asynchronous background file system watcher to auto-refresh changed/created files without UI stutter.

### Phase 6: Git Status & Diff View
- [ ] Background thread querying `git status --porcelain` for modified (`M`), added (`?`/`A`), and deleted (`D`) file markers in the tree.
- [ ] Side-by-side or unified diff panel rendering `git diff HEAD <file>` with color-coded additions (green) and deletions (red).

### Phase 7: Verification, Benchmarking & Packaging
- [ ] **Memory Stress Testing**:
  * Open 20+ files concurrently $\rightarrow$ Validate process RAM remains $< 100\text{ MB}$.
  * Continuous output stream test (100,000 lines) $\rightarrow$ Confirm ring buffer holds memory flat.
  * 2-hour idle soak test $\rightarrow$ Verify zero memory leakage ($\pm 2\text{ MB}$).
- [ ] **Execution Safety Testing**:
  * Infinite loop script execution $\rightarrow$ Verify Stop button cleanly terminates child process with zero orphans.
  * Invalid command / missing compiler in `PATH` $\rightarrow$ Validate clean error notification without crash.
- [ ] **Cross-Platform Bundles**:
  * Windows: Single portable `.exe` or WiX/InnoSetup installer.
  * Linux: Portable standalone binary or `AppImage`.
  * macOS: Signed `.app` bundle.

---

## 4. Verification & Validation Checklist

| Test Item | Verification Command / Procedure | Expected Pass Criteria |
|---|---|---|
| **Memory Footprint** | Monitor with Task Manager / `htop` / Activity Monitor | Idle $< 60\text{ MB}$, Active $< 85\text{ MB}$ |
| **Startup Time** | Time to interactive stage (`std::chrono` on launch) | $< 100\text{ ms}$ |
| **No-AI & Privacy** | Inspect network connections via Wireshark / Netstat | Zero outbound network calls |
| **Async Execution** | Run `python -c "import time; [print(i, flush=True) or time.sleep(0.5) for i in range(10)]"` | Output streams line-by-line; UI remains 60 FPS |
| **Process Termination** | Run infinite loop $\rightarrow$ Press [Stop] | Child process killed immediately; CPU returns to $< 2\%$ |
| **Cross-Platform Build** | Compile on Windows (MSVC/MinGW), Linux (GCC), macOS (Clang) | 0 compilation errors, identical UI behavior |
