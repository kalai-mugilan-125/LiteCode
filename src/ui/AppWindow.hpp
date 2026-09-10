#pragma once

#include <memory>
#include <string>
#include "editor/EditorManager.hpp"
#include "exec/ProcessRunner.hpp"
#include "FileTreePanel.hpp"
#include "TerminalPanel.hpp"
#include "StatusBar.hpp"

struct GLFWwindow;

namespace LiteCode {

class AppWindow {
public:
    AppWindow();
    ~AppWindow();

    bool Initialize(int width = 1280, int height = 800, const char* title = "LiteCode - Lightweight Editor (Strict No-AI)");
    void Run();
    void Shutdown();

private:
    void SetupTheme();
    void RenderUI();
    void RenderMenuBar();
    void RenderEditorArea();
    void HandleKeyboardShortcuts();

    GLFWwindow* m_window{nullptr};
    std::unique_ptr<EditorManager> m_editorManager;
    std::unique_ptr<ProcessRunner> m_processRunner;
    std::unique_ptr<FileTreePanel> m_fileTreePanel;
    std::unique_ptr<TerminalPanel> m_terminalPanel;
    std::unique_ptr<StatusBar> m_statusBar;

    bool m_firstFrame{true};
    bool m_showAboutDialog{false};
};

} // namespace LiteCode
