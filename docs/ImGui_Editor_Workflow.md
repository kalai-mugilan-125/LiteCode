# Dear ImGui Code Editor
## System Design & Workflow Tracker
**Windows · C++17 · OpenGL 3.3 · Dear ImGui · vcpkg**

### PROJECT STATUS TRACKER

## Project overview
This document tracks the full system design and build workflow for a lightweight native code editor built with Dear ImGui and OpenGL on Windows. It is intended as a living checklist — update the status column in each checkpoint table as you progress.

## Architecture summary
Three independent layers work together:
* **Graphics layer** — GLFW window + OpenGL 3.3 Core Profile context + Dear ImGui backend
* **UI layer** — Dear ImGui docking, ImGuiColorTextEdit syntax editor, output panel
* **Async execution layer** — `std::thread` worker, `CreateProcess` pipe, mutex-guarded output queue

## Memory targets (Windows)
| Component | Min (MB) | Max (MB) | Type |
|---|---|---|---|
| Windows GPU driver + GLFW context | 40 | 60 | Fixed |
| Dear ImGui + render loop | 3 | 5 | Fixed |
| Syntax highlighting (ImGuiColorTextEdit) | 1 | 3 | Per file |
| File tree (std::filesystem walk) | 2 | 8 | Scales w/ dir |
| Multi-tab (5 open buffers) | 5 | 15 | Per tab |
| Terminal output queue (capped 10k lines) | 2 | 8 | Capped |
| Find & replace index | 1 | 5 | Per project |
| Git diff (shell-based) | 5 | 15 | While active |
| Code minimap | 3 | 6 | Per file |
| **TOTAL (5 tabs, full features)** | **62** | **125** | **Realistic** |

*VSCode comparison: VSCode idle with no extensions consumes 400–600 MB on Windows. Your editor targets 5–8× less memory across all usage scenarios.*

## PHASE 1: Environment & project setup

### 1.1 Toolchain setup
* Install Visual Studio 2022 (MSVC) or mingw-w64 with GCC — ensure C++17 support
* Install CMake ≥ 3.20 and add to system PATH
* Install vcpkg and set `VCPKG_ROOT` environment variable
* Run: `vcpkg install glfw3 glad imgui`

### 1.2 Project structure
* `CMakeLists.txt` — root build file with vcpkg toolchain
* `src/main.cpp` — application entry point
* `src/editor/` — ImGuiColorTextEdit integration
* `src/exec/` — subprocess and pipe management
* `src/ui/` — panel layout, docking setup
* `third_party/` — vendored headers if not using vcpkg

### 1.3 CMakeLists.txt essentials
* Set `CMAKE_CXX_STANDARD` to 17
* Set `WIN32_EXECUTABLE TRUE` to suppress console window
* Link: `glfw`, `glad::glad`, `imgui::imgui`
* Pass `-DCMAKE_TOOLCHAIN_FILE=vcpkg/scripts/buildsystems/vcpkg.cmake`

### Phase 1 checkpoints
| Checkpoint | What to test | Expected result | Status |
|---|---|---|---|
| CMake configures without errors | `cmake --preset default` | Exits with code 0 | ☐ Not started |
| vcpkg packages resolved | `cmake --build` — check linker | No unresolved externals | ☐ Not started |
| Empty window opens | Run `.exe` — blank GLFW window | Window appears, no crash | ☐ Not started |
| No console window behind app | Check taskbar / Task Manager | Only one process listed | ☐ Not started |
| Build time under 60s (clean) | Measure `cmake --build` timing | < 60 seconds on your machine | ☐ Not started |

## PHASE 2: Core architecture & systems

### 2.1 Graphics layer
* Initialise GLFW with `glfwInit()` and create window via `glfwCreateWindow()`
* Load OpenGL with `gladLoadGLLoader((GLADloadproc)glfwGetProcAddress)`
* Set up Dear ImGui context: `ImGui::CreateContext()`, `ImGui_ImplGlfw_InitForOpenGL()`, `ImGui_ImplOpenGL3_Init()`
* Enable docking: set `ImGuiConfigFlags_DockingEnable` in `ImGui::GetIO().ConfigFlags`
* Use `glfwWaitEventsTimeout(0.016)` instead of `glfwPollEvents()` to reduce idle CPU usage

### 2.2 UI layer — editor panel
* Integrate ImGuiColorTextEdit — clone into `third_party/` or add via FetchContent
* Instantiate `TextEditor`, call `SetLanguageDefinition()` for each supported language
* Language map: Python → python, C++ → g++/clang++, JavaScript → node
* Store active buffer as `std::string`, sync with `TextEditor::GetText()` each frame
* Render inside an `ImGui::Begin()` / `ImGui::End()` docked panel

### 2.3 Async execution layer
* Worker thread: `std::thread m_worker`
* Shared queue: `std::queue<std::string> m_outputQueue`
* Lock: `std::mutex m_mutex` — always use `std::lock_guard<std::mutex>`
* Subprocess: `CreateProcess()` with `STARTF_USESTDHANDLES` — never use `popen()` on Windows
* Store `PROCESS_INFORMATION.hProcess` — call `TerminateProcess(hProcess, 0)` on window close
* Worker pushes line chunks under lock; UI thread pops at frame start under lock
* Detach or join worker thread in destructor — never leave it running after `main()` exits

### Phase 2 checkpoints
| Checkpoint | What to test | Expected result | Status |
|---|---|---|---|
| ImGui renders at target FPS | Open editor, check frame time overlay | 60 FPS stable (VSync on) | ☐ Not started |
| Docking works | Drag panels, resize, float | Panels snap and persist layout | ☐ Not started |
| Syntax colours render | Open a `.py` or `.cpp` file | Keywords highlighted correctly | ☐ Not started |
| No frame drop during subprocess | Run a long compile, watch FPS | UI stays at 60 FPS | ☐ Not started |
| mutex protects queue | Run with Thread Sanitizer (TSan) | Zero data race reports | ☐ Not started |
| Process killed on window close | Start subprocess, close window | No orphan in Task Manager | ☐ Not started |
| Idle CPU below 2% | Leave editor open, check Task Manager | CPU ≤ 2% at idle | ☐ Not started |

## PHASE 3: Compilation pipeline & build workflow

### 3.1 Language command map
* Store as `std::unordered_map<std::string, std::string>`
* Python → `python "%FILE%"`
* C++ → `g++ "%FILE%" -o "%OUT%" && "%OUT%"`
* JavaScript → `node "%FILE%"`
* Read from a config file (e.g. `languages.json`) so users can extend it without recompiling

### 3.2 File lifecycle (Windows)
* On Run: call `TextEditor::GetText()` to get current buffer content
* Write to `std::filesystem::temp_directory_path() / "_codepad_run.<ext>"`
* Set working directory via `STARTUPINFO` or `SetCurrentDirectory` before `CreateProcess`
* After subprocess exits: delete temp file with `std::filesystem::remove()`
* On error: log to output panel, do not leave temp file on disk

### 3.3 Output streaming
* Read from pipe handle in worker thread using `ReadFile()` in a loop
* Split raw bytes into lines, push each line into `m_outputQueue` under lock
* UI thread: at start of each frame, swap queue into local vector under lock, then render
* Cap output vector at 10,000 lines — drop oldest when exceeded
* Auto-scroll: call `ImGui::SetScrollHereY(1.0f)` only when `GetScrollY() >= GetScrollMaxY() - 20.0f`

### Phase 3 checkpoints
| Checkpoint | What to test | Expected result | Status |
|---|---|---|---|
| Python script runs and outputs | Run `hello_world.py` via editor | Output appears in terminal panel | ☐ Not started |
| C++ compiles and runs | Run `hello_world.cpp` via editor | Compile output + program output shown | ☐ Not started |
| Temp file deleted after run | Check `%TEMP%` folder post-run | No `_codepad_run.*` files remain | ☐ Not started |
| Long output auto-scrolls | Run a script printing 1000 lines | Terminal follows output to bottom | ☐ Not started |
| Output cap holds at 10k lines | Print 15000 lines, check RAM | RAM stays under budget, no crash | ☐ Not started |
| Working dir set correctly | Script reads a local file by name | Finds file relative to script path | ☐ Not started |
| Stderr captured separately | Run script with intentional error | Error text appears in terminal | ☐ Not started |

## PHASE 4: VSCode-like features

### 4.1 File tree panel
* Walk project directory using `std::filesystem::recursive_directory_iterator`
* Render with `ImGui::TreeNode()` per directory, selectable leaf per file
* On file select: read file to string, call `TextEditor::SetText()`, open new tab
* Refresh button triggers re-walk — do not walk every frame (expensive)
* Exclude `.git/`, `build/`, `__pycache__/` from the walk

### 4.2 Multi-tab editing
* Store tabs as `std::vector<EditorTab>` where `EditorTab` holds `{ path, TextEditor, isDirty }`
* Render with `ImGui::BeginTabBar()` / `ImGui::BeginTabItem()`
* Mark tab dirty (•) when buffer differs from last saved content
* Ctrl+S saves active tab: write buffer to original file path
* Close tab: check `isDirty`, prompt to save if true

### 4.3 Find & replace
* Implement with `TextEditor::FindNextOccurrence()` or raw `std::string::find()`
* Render as a floating `ImGui` child window toggled by Ctrl+F
* Support case-sensitive and whole-word toggle checkboxes
* Highlight matches using `TextEditor::SetErrorMarkers()` with a custom colour

### 4.4 Git diff view
* Shell out to: `git diff --unified=3 HEAD <filepath>` via `CreateProcess`
* Parse unified diff output: lines starting with `+` are additions, `-` are deletions
* Render in a side panel using coloured `ImGui::TextColored()` calls
* Trigger on file save — not on every keypress

### 4.5 Minimap
* Render a scaled-down read-only ImGuiColorTextEdit instance at ~15% width
* Or: rasterise lines as coloured rectangles into an OpenGL texture, render as `ImGui::Image()`
* Texture approach is cheaper — update only when buffer changes
* Clicking minimap scrolls main editor to proportional position

### Phase 4 checkpoints
| Checkpoint | What to test | Expected result | Status |
|---|---|---|---|
| File tree renders project | Open a folder with 50+ files | Tree shows all files, no freeze | ☐ Not started |
| Tab switching preserves edits | Edit in tab A, switch to B, back to A | Tab A content unchanged | ☐ Not started |
| Dirty marker shows on edit | Type in any tab | • appears in tab label | ☐ Not started |
| Ctrl+S saves to disk | Edit and Ctrl+S, check file | File updated on disk | ☐ Not started |
| Find highlights all matches | Search for a common keyword | All occurrences highlighted | ☐ Not started |
| Git diff shows correct hunks | Edit a tracked file, open diff view | Correct +/- lines shown | ☐ Not started |
| Minimap scrolls main editor | Click minimap near bottom | Main editor scrolls to that region | ☐ Not started |

## Compatibility testing

### Windows version compatibility
| Test scenario | Tool / method | Pass condition | Notes |
|---|---|---|---|
| Windows 10 (21H2+) | Run `.exe` on Win10 VM | Launches, renders, no DLL errors | Target minimum |
| Windows 11 | Run on native Win11 machine | Full feature parity with Win10 | Primary dev target |
| Windows Server 2019 | Run on Server VM (headless risk) | OpenGL context created successfully | Optional — test if deploying to servers |
| 32-bit Windows | Attempt build with x86 target | Expected: fail gracefully or exclude | Drop 32-bit — not worth support cost |

### GPU & driver compatibility
| Test scenario | Tool / method | Pass condition | Notes |
|---|---|---|---|
| Intel integrated (UHD 620/730) | Run on Intel iGPU laptop | 60 FPS, no rendering artifacts | Most common dev machine GPU |
| Nvidia discrete (GTX/RTX) | Run on Nvidia machine | 60 FPS, VSync locks correctly | Should work out of the box |
| AMD discrete (RX series) | Run on AMD machine | 60 FPS, no shader errors | Test with OpenGL 3.3 Core Profile |
| Very old GPU (OpenGL < 3.3) | Check GL version string | Show error dialog and exit cleanly | Do not crash — degrade gracefully |
| Remote Desktop / RDP session | Open editor over RDP | Software fallback or clear error | OpenGL may not work over RDP |

### Compiler & runtime compatibility
| Test scenario | Tool / method | Pass condition | Notes |
|---|---|---|---|
| MSVC 2022 (x64) | `cmake --build` with MSVC | Builds clean, zero warnings at `/W3` | Primary compiler |
| MSVC 2019 (x64) | `cmake --build` with VS2019 toolset | Builds with C++17 flag | Common on older dev machines |
| GCC 12+ (mingw-w64) | `cmake -G "MinGW Makefiles"` | Builds and runs correctly | Alternative for open-source builds |
| Missing MSVC runtime | Run on clean Windows VM | App launches without VC++ redist prompt | Bundle vcredist or use static linking |

### Language runtime compatibility
| Test scenario | Tool / method | Pass condition | Notes |
|---|---|---|---|
| Python not installed | Remove Python from PATH, run Python file | Clear error: 'Python not found in PATH' | Never crash — show message in terminal panel |
| Python 3.8 vs 3.12 | Test with both versions | Script runs correctly on both | Do not hardcode 'python3' — use 'python' |
| Node.js not installed | Remove Node, run `.js` file | Clear error: 'Node not found in PATH' | Same pattern as Python |
| g++ not installed | Remove g++, run `.cpp` file | Clear error: 'Compiler not found' | Suggest install path in error message |
| Long PATH (> 32k chars) | Simulate long PATH env var | CreateProcess does not truncate PATH | Windows has a 32767 char env limit |

### Memory & performance validation
| Test scenario | Tool / method | Pass condition | Notes |
|---|---|---|---|
| Idle memory budget | Open editor, wait 60s, check Task Manager | Single process ≤ 60 MB | Use Process Explorer for accurate reading |
| Full feature memory budget | Open 5 tabs, run code, check RAM | Total process ≤ 160 MB | Compare against VSCode baseline |
| Frame rate under load | Run a long build, watch FPS counter | UI holds 60 FPS throughout | Add ImGui FPS overlay: `ImGui::GetIO().Framerate` |
| No memory growth over time | Leave editor open for 2 hours | RAM stays flat (±5 MB) | Growth = memory leak — use Heaptrack or Dr. Memory |
| Thread safety under stress | Rapidly click Run multiple times | No crash, no double-free | Build with `/fsanitize=address` on MSVC |

### Stress & edge case tests
| Test scenario | Tool / method | Pass condition | Notes |
|---|---|---|---|
| Very large file (5MB+ source) | Open a large generated `.cpp` file | Editor loads, scrolling is smooth | ImGuiColorTextEdit may need line limit |
| File with CRLF line endings | Open Windows-native text file | Line endings handled, no `^M` artifacts | Normalise on load: strip `\r` |
| Unicode filename / path | Save to `C:\用户\project\file.py` | File written and read correctly | Use `std::filesystem` UTF-8 paths |
| Spaces in project path | Place project in `C:\My Projects\` | CreateProcess quotes path correctly | Always quote `%FILE%` in command strings |
| Rapid tab open/close (50 tabs) | Script-open 50 files rapidly | No crash, memory returns after close | Check for `TextEditor` destructor leaks |
| Kill process mid-run | Start long run, click Stop button | Process terminates, UI stays stable | TerminateProcess + CloseHandle both handles |

## Status legend & workflow notes

### Checkpoint status codes
* ☐ Not started — task not yet begun
* ⚡ In progress — currently being implemented
* ✓ Passed — checkpoint verified and working
* ✗ Failed — test failed, issue logged
* ⊘ Skipped — deferred or not applicable

### Recommended test order
1. Phase 1 fully before Phase 2 — build must work before writing features
2. Phase 2 graphics + docking before any feature panels — layout must be stable
3. Phase 2 async checkpoint (mutex/TSan) before Phase 3 — no point debugging output if threading is broken
4. Phase 3 full before Phase 4 — execution pipeline must work before adding more UI on top
5. Compatibility tests after Phase 4 complete — test on clean machines, not your dev machine

### Tools to have open during development
* **Task Manager (Details tab)** — watch process memory in real time
* **Process Explorer (Sysinternals)** — more accurate than Task Manager, shows handle leaks
* **Visual Studio Diagnostic Tools** — CPU and memory timeline during debug sessions
* **RenderDoc** — if you see visual glitches, capture a frame to inspect OpenGL calls
* **Dr. Memory or AddressSanitizer (`/fsanitize=address`)** — catch use-after-free and buffer overflows

### Known Windows gotchas to watch for
* `CreateProcess`: always quote file paths in `lpCommandLine` — spaces in path will break it
* `CloseHandle`: call on both `hProcess` and `hThread` from `PROCESS_INFORMATION` after use
* `glfwWaitEventsTimeout`: use instead of `glfwPollEvents` to avoid 100% CPU at idle
* `std::filesystem` paths: use `u8string()` when passing to Windows API for Unicode safety
* OpenGL on RDP: GLFW will fail to create context — detect and show a helpful error, do not crash

---
*Document generated for Panjavan · Dear ImGui Code Editor project · Windows build*
