# LiteCode Java System Design & Architecture

> **Application**: LiteCode — High-Security Lightweight Code Editor  
> **Platform**: Java 21 LTS · JavaFX · Pure Object-Oriented Architecture  
> **Security Profile**: Sandboxed Filesystem · External Clipboard Guard · Offline & Telemetry-Free  

---

## 1. High-Level System Architecture

LiteCode is built on a modular, decoupled Object-Oriented Architecture centered around a decoupled **EventBus** and clean domain separation.

```mermaid
graph TD
    subgraph UI_Layer ["Presentation Layer (JavaFX / RichTextFX)"]
        ML[MainLayout]
        MB[MenuBar]
        FTP[FileTreePanel]
        ETP[EditorTabPane]
        CA[CodeArea + LineNumbers]
        TP[TerminalPanel]
        SB[StatusBar]
        TM[ThemeManager: Dark / Light]
    end

    subgraph Security_Layer ["Security & Policy Enforcement Layer"]
        CG[ClipboardGuard <br/> Anti-External Paste Protection]
        SFS[SecureFileSystem <br/> Path Traversal Defense & Atomic I/O]
    end

    subgraph Core_Layer ["Core Domain & State Management"]
        EC[EditorContext]
        EB[EventBus: Pub/Sub Broker]
        FEM[FileEditorModel]
    end

    subgraph Execution_Layer ["Execution Engine (Strategy Pattern)"]
        CES[CliExecutionStrategy]
        ES[<<ExecutionStrategy>> Interface]
        ST[ShellType: PowerShell / CMD / Bash]
        LCM[LanguageCommandMap]
        PR[ProcessRunner]
    end

    %% UI connections
    ML --> MB
    ML --> FTP
    ML --> ETP
    ML --> TP
    ML --> SB
    ETP --> CA
    ML --> TM

    %% Security connections
    ETP --> CG
    ETP --> SFS
    FTP --> SFS

    %% Core wiring
    ML --> EC
    ETP --> FEM
    EC --> EB
    EC --> SFS
    EC --> LCM

    %% Execution wiring
    TP --> PR
    PR --> CES
    CES -.-> ES
    CES --> ST
    PR --> LCM
```

---

## 2. Clipboard Security System (Anti-Copy-Paste Guard)

The **ClipboardGuard** intercepts and validates clipboard transactions to prevent students/developers from pasting code copied from external sources (such as ChatGPT, Stack Overflow, web browsers, external editors, or chat apps).

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant CA as CodeArea
    participant CG as ClipboardGuard
    participant SC as System Clipboard
    participant UI as Alert Dialog / Status Bar

    %% Internal Copy
    rect rgb(30, 45, 60)
    Note over User,CG: Scenario A: Internal Copy (Allowed)
    User->>CA: Press Ctrl+C / Ctrl+X or Right-Click Copy
    CA->>CG: recordInternalCopy(selectedText)
    CG-->>CG: Store hash & string of internally copied text
    CA->>SC: Set clipboard content
    end

    %% Paste Attempt
    rect rgb(45, 30, 40)
    Note over User,UI: Scenario B: Paste Action
    User->>CA: Press Ctrl+V / Shift+Insert / Right-Click Paste
    CA->>SC: Read system clipboard text
    CA->>CG: isPasteAllowed(clipboardText)
    
    alt Clipboard text == internal copy text OR Protection disabled
        CG-->>CA: true (Allow)
        CA->>CA: Insert text into document
    else Clipboard text is from external source
        CG-->>CA: false (Denied)
        CA->>CA: event.consume() (Cancel insertion)
        CA->>UI: Trigger Security Warning Dialog
        UI-->>User: "⚠️ External Paste Blocked: Pasting from external applications is prohibited"
    end
    end
```

---

## 3. Dynamic Theme System (Light & Dark Modes)

LiteCode features a zero-restart, dynamic stylesheet switching architecture driven by **ThemeManager**.

```mermaid
flowchart LR
    UserTrigger["User Trigger <br/> (Status Bar Button / Ctrl+T / Menu)"] --> TM[ThemeManager]
    
    TM -->|Check Active| ModeCheck{Is Dark?}
    
    ModeCheck -->|Yes| ApplyLight["Apply Light Theme <br/> light-theme.css"]
    ModeCheck -->|No| ApplyDark["Apply Dark Theme <br/> dark-theme.css"]
    
    ApplyLight --> UpdateScene["scene.getStylesheets().setAll(light-theme.css)"]
    ApplyDark --> UpdateScene2["scene.getStylesheets().setAll(dark-theme.css)"]
    
    UpdateScene --> SavePref["Preferences.put('active_theme', theme)"]
    UpdateScene2 --> SavePref
    
    SavePref --> Render["Dynamic UI Re-render (Editor, Tabs, Explorer, Status Bar)"]
```

### Color Contrast Specifications:
* **Dark Mode (`dark-theme.css`)**:
  * Keywords: `#4fc1ff` (Cyan, normal weight)
  * Types: `#4ec9b0` (Mint Teal, normal weight)
  * Comments: `#7ca668` (High-contrast Sage Green Italic)
  * Punctuation / Semicolons: `#d4d4d4` (Bright Silver)
  * Background: `#1e1e1e` | Plain Text: `#e0e0e0`
  * Terminal: Dark console (`#0d0d0d`), prompt `#38bdf8`, text `#d4d4d4`
* **Light Mode (`light-theme.css`)**:
  * Keywords: `#0000ff` (Royal Blue, normal weight)
  * Types: `#267f99` (Deep Teal, normal weight)
  * Strings: `#a31515` (Crimson Red)
  * Comments: `#008000` (Forest Green Italic)
  * Numbers: `#098658` (Emerald Green)
  * Background: `#ffffff` | Plain Text: `#1f2328`
  * Terminal: Light console (`#ffffff` / `#f6f8fa`), prompt `#0969da`, text `#1f2328`

---

## 4. Class & OOP Design Patterns

```mermaid
classDiagram
    class ExecutionStrategy {
        <<interface>>
        +execute(String command, File workingDir) Process
        +getName() String
    }

    class CliExecutionStrategy {
        -ShellType activeShell
        +INSTANCE: CliExecutionStrategy
        +setActiveShell(ShellType shell)
        +getActiveShell() ShellType
        +execute(String command, File workingDir) Process
    }

    class ShellType {
        <<enumeration>>
        POWERSHELL
        CMD
        BASH
        +buildArgs(String cmd) List~String~
        +generatePrompt(String dir) String
    }

    class SecureFileSystem {
        -Path workspaceRoot
        +resolveSafe(Path base, String rel) Path
        +readFile(Path path) String
        +writeFileAtomic(Path path, String content)
    }

    class ClipboardGuard {
        -boolean blockExternalPaste$
        -String lastInternalCopiedText$
        +recordInternalCopy(String text)$
        +isPasteAllowed(String text)$ boolean
        +setBlockExternalPasteEnabled(boolean enabled)$
    }

    class ThemeManager {
        -Theme currentTheme$
        +applyTheme(Scene scene, Theme theme)$
        +toggleTheme(Scene scene)$ Theme
        +isDark()$ boolean
    }

    class EventBus {
        -Map subscriptions
        +subscribe(EditorEvent event, Consumer handler)
        +publish(EditorEvent event, Object data)
    }

    ExecutionStrategy <|.. CliExecutionStrategy
    CliExecutionStrategy --> ShellType
    EditorTabPane ..> ClipboardGuard : enforces
    MainLayout ..> ThemeManager : switches
    EditorContext --> SecureFileSystem
    EditorContext --> EventBus
```

---

## 5. Standalone Distribution Architecture

The application is deployed as a fully self-contained Windows application using JDK 21 `jpackage`.

```
dist/LiteCodeJava/
├── LiteCodeJava.exe           # Native Windows launcher
├── languages.json             # Execution mappings & compiler templates
├── runtime/                   # Bundled modular Java 21 LTS runtime (no system Java required)
│   ├── bin/
│   └── lib/
└── app/
    ├── LiteCodeJava.cfg       # Launcher configuration (main class, heap options)
    ├── languages.json
    └── java-code-editor-1.0.0.jar  # Shaded fat JAR containing application & dependencies
```
