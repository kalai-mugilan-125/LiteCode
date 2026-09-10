#include "AppWindow.hpp"
#include <GLFW/glfw3.h>
#include "imgui.h"
#include "imgui_internal.h"
#include "backends/imgui_impl_glfw.h"
#include "backends/imgui_impl_opengl3.h"
#include <iostream>

namespace LiteCode {

AppWindow::AppWindow() {
    m_editorManager = std::make_unique<EditorManager>();
    m_processRunner = std::make_unique<ProcessRunner>();
    m_fileTreePanel = std::make_unique<FileTreePanel>(*m_editorManager);
    m_terminalPanel = std::make_unique<TerminalPanel>(*m_editorManager, *m_processRunner);
    m_statusBar = std::make_unique<StatusBar>(*m_editorManager);
}

AppWindow::~AppWindow() {
    Shutdown();
}

bool AppWindow::Initialize(int width, int height, const char* title) {
    if (!glfwInit()) {
        std::cerr << "Failed to initialize GLFW" << std::endl;
        return false;
    }

    // OpenGL 3.3 Core
    glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
    glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
    glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
#ifdef __APPLE__
    glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GL_TRUE);
#endif

    m_window = glfwCreateWindow(width, height, title, nullptr, nullptr);
    if (!m_window) {
        std::cerr << "Failed to create GLFW window" << std::endl;
        glfwTerminate();
        return false;
    }

    glfwMakeContextCurrent(m_window);
    glfwSwapInterval(1); // Enable V-Sync for stable 60 FPS and low power

    // Setup Dear ImGui context
    IMGUI_CHECKVERSION();
    ImGui::CreateContext();
    ImGuiIO& io = ImGui::GetIO();
    io.ConfigFlags |= ImGuiConfigFlags_NavEnableKeyboard;
    io.ConfigFlags |= ImGuiConfigFlags_DockingEnable;

    SetupTheme();

    // Setup Platform/Renderer backends
    ImGui_ImplGlfw_InitForOpenGL(m_window, true);
    ImGui_ImplOpenGL3_Init("#version 130");

    // Open an initial untitled file
    m_editorManager->NewFile();

    return true;
}

void AppWindow::SetupTheme() {
    ImGuiStyle& style = ImGui::GetStyle();
    ImVec4* colors = style.Colors;

    // Window & Frame styling
    style.WindowRounding = 0.0f;
    style.ChildRounding = 0.0f;
    style.FrameRounding = 3.0f;
    style.PopupRounding = 3.0f;
    style.ScrollbarRounding = 4.0f;
    style.GrabRounding = 3.0f;
    style.TabRounding = 3.0f;
    style.WindowBorderSize = 1.0f;
    style.FrameBorderSize = 0.0f;

    // VS Code Dark Theme Colors
    colors[ImGuiCol_Text]                  = ImVec4(0.86f, 0.86f, 0.86f, 1.00f);
    colors[ImGuiCol_TextDisabled]          = ImVec4(0.50f, 0.50f, 0.50f, 1.00f);
    colors[ImGuiCol_WindowBg]              = ImVec4(0.12f, 0.12f, 0.12f, 1.00f); // #1E1E1E
    colors[ImGuiCol_ChildBg]               = ImVec4(0.14f, 0.14f, 0.15f, 1.00f); // #252526
    colors[ImGuiCol_PopupBg]               = ImVec4(0.16f, 0.16f, 0.17f, 1.00f);
    colors[ImGuiCol_Border]                = ImVec4(0.24f, 0.24f, 0.26f, 1.00f);
    colors[ImGuiCol_BorderShadow]          = ImVec4(0.00f, 0.00f, 0.00f, 0.00f);
    colors[ImGuiCol_FrameBg]               = ImVec4(0.18f, 0.18f, 0.19f, 1.00f);
    colors[ImGuiCol_FrameBgHovered]        = ImVec4(0.24f, 0.24f, 0.26f, 1.00f);
    colors[ImGuiCol_FrameBgActive]         = ImVec4(0.28f, 0.28f, 0.30f, 1.00f);
    colors[ImGuiCol_TitleBg]               = ImVec4(0.12f, 0.12f, 0.12f, 1.00f);
    colors[ImGuiCol_TitleBgActive]         = ImVec4(0.15f, 0.15f, 0.16f, 1.00f);
    colors[ImGuiCol_TitleBgCollapsed]      = ImVec4(0.12f, 0.12f, 0.12f, 1.00f);
    colors[ImGuiCol_MenuBarBg]             = ImVec4(0.18f, 0.18f, 0.19f, 1.00f);
    colors[ImGuiCol_ScrollbarBg]           = ImVec4(0.12f, 0.12f, 0.12f, 0.50f);
    colors[ImGuiCol_ScrollbarGrab]         = ImVec4(0.30f, 0.30f, 0.32f, 1.00f);
    colors[ImGuiCol_ScrollbarGrabHovered]  = ImVec4(0.40f, 0.40f, 0.42f, 1.00f);
    colors[ImGuiCol_ScrollbarGrabActive]   = ImVec4(0.50f, 0.50f, 0.52f, 1.00f);
    colors[ImGuiCol_CheckMark]             = ImVec4(0.00f, 0.48f, 0.80f, 1.00f);
    colors[ImGuiCol_SliderGrab]            = ImVec4(0.00f, 0.48f, 0.80f, 1.00f);
    colors[ImGuiCol_SliderGrabActive]      = ImVec4(0.10f, 0.58f, 0.90f, 1.00f);
    colors[ImGuiCol_Button]                = ImVec4(0.22f, 0.22f, 0.24f, 1.00f);
    colors[ImGuiCol_ButtonHovered]         = ImVec4(0.28f, 0.28f, 0.30f, 1.00f);
    colors[ImGuiCol_ButtonActive]          = ImVec4(0.00f, 0.48f, 0.80f, 1.00f);
    colors[ImGuiCol_Header]                = ImVec4(0.20f, 0.20f, 0.22f, 1.00f);
    colors[ImGuiCol_HeaderHovered]         = ImVec4(0.26f, 0.26f, 0.28f, 1.00f);
    colors[ImGuiCol_HeaderActive]          = ImVec4(0.00f, 0.48f, 0.80f, 1.00f);
    colors[ImGuiCol_Separator]             = ImVec4(0.24f, 0.24f, 0.26f, 1.00f);
    colors[ImGuiCol_SeparatorHovered]      = ImVec4(0.32f, 0.32f, 0.34f, 1.00f);
    colors[ImGuiCol_SeparatorActive]       = ImVec4(0.00f, 0.48f, 0.80f, 1.00f);
    colors[ImGuiCol_ResizeGrip]            = ImVec4(0.20f, 0.20f, 0.22f, 0.00f);
    colors[ImGuiCol_ResizeGripHovered]     = ImVec4(0.30f, 0.30f, 0.32f, 0.50f);
    colors[ImGuiCol_ResizeGripActive]      = ImVec4(0.00f, 0.48f, 0.80f, 1.00f);
    colors[ImGuiCol_Tab]                   = ImVec4(0.18f, 0.18f, 0.19f, 1.00f);
    colors[ImGuiCol_TabHovered]            = ImVec4(0.26f, 0.26f, 0.28f, 1.00f);
    colors[ImGuiCol_TabActive]             = ImVec4(0.12f, 0.12f, 0.12f, 1.00f);
    colors[ImGuiCol_TabUnfocused]          = ImVec4(0.18f, 0.18f, 0.19f, 1.00f);
    colors[ImGuiCol_TabUnfocusedActive]    = ImVec4(0.14f, 0.14f, 0.15f, 1.00f);
    colors[ImGuiCol_DockingPreview]        = ImVec4(0.00f, 0.48f, 0.80f, 0.60f);
    colors[ImGuiCol_DockingEmptyBg]        = ImVec4(0.10f, 0.10f, 0.10f, 1.00f);
}

void AppWindow::HandleKeyboardShortcuts() {
    ImGuiIO& io = ImGui::GetIO();
    if (io.KeyCtrl) {
        if (ImGui::IsKeyPressed(ImGuiKey_S)) {
            m_editorManager->SaveActiveTab();
        } else if (ImGui::IsKeyPressed(ImGuiKey_N)) {
            m_editorManager->NewFile();
        } else if (ImGui::IsKeyPressed(ImGuiKey_W)) {
            m_editorManager->CloseTab(m_editorManager->GetActiveTabIndex());
        } else if (ImGui::IsKeyPressed(ImGuiKey_F)) {
            m_editorManager->showSearchBar = !m_editorManager->showSearchBar;
        }
    }

    if (ImGui::IsKeyPressed(ImGuiKey_F5)) {
        if (io.KeyShift) {
            m_terminalPanel->StopExecution();
        } else {
            m_terminalPanel->RunActiveFile();
        }
    }
}

void AppWindow::RenderMenuBar() {
    if (ImGui::BeginMainMenuBar()) {
        if (ImGui::BeginMenu("File")) {
            if (ImGui::MenuItem("New File", "Ctrl+N")) {
                m_editorManager->NewFile();
            }
            if (ImGui::MenuItem("Save", "Ctrl+S")) {
                m_editorManager->SaveActiveTab();
            }
            if (ImGui::MenuItem("Close File", "Ctrl+W")) {
                m_editorManager->CloseTab(m_editorManager->GetActiveTabIndex());
            }
            ImGui::Separator();
            if (ImGui::MenuItem("Exit", "Alt+F4")) {
                glfwSetWindowShouldClose(m_window, GLFW_TRUE);
            }
            ImGui::EndMenu();
        }

        if (ImGui::BeginMenu("Edit")) {
            auto* activeTab = m_editorManager->GetActiveTab();
            if (ImGui::MenuItem("Undo", "Ctrl+Z", false, activeTab && activeTab->editor->CanUndo())) {
                if (activeTab) activeTab->editor->Undo();
            }
            if (ImGui::MenuItem("Redo", "Ctrl+Y", false, activeTab && activeTab->editor->CanRedo())) {
                if (activeTab) activeTab->editor->Redo();
            }
            ImGui::Separator();
            if (ImGui::MenuItem("Find / Replace", "Ctrl+F")) {
                m_editorManager->showSearchBar = !m_editorManager->showSearchBar;
            }
            ImGui::EndMenu();
        }

        if (ImGui::BeginMenu("Run")) {
            if (ImGui::MenuItem("Run Active File", "F5", false, !m_processRunner->IsRunning())) {
                m_terminalPanel->RunActiveFile();
            }
            if (ImGui::MenuItem("Stop Execution", "Shift+F5", false, m_processRunner->IsRunning())) {
                m_terminalPanel->StopExecution();
            }
            ImGui::EndMenu();
        }

        if (ImGui::BeginMenu("Help")) {
            if (ImGui::MenuItem("About LiteCode")) {
                m_showAboutDialog = true;
            }
            ImGui::EndMenu();
        }

        ImGui::EndMainMenuBar();
    }
}

void AppWindow::RenderEditorArea() {
    ImGui::Begin("EDITOR", nullptr, ImGuiWindowFlags_None);

    // Search bar banner if active
    if (m_editorManager->showSearchBar) {
        ImGui::PushStyleColor(ImGuiCol_ChildBg, ImVec4(0.20f, 0.20f, 0.22f, 1.0f));
        ImGui::BeginChild("SearchBarArea", ImVec2(0, 36), true, ImGuiWindowFlags_NoScrollbar);

        ImGui::AlignTextToFramePadding();
        ImGui::Text("Find:");
        ImGui::SameLine();
        ImGui::SetNextItemWidth(180);
        if (ImGui::InputText("##findInput", m_editorManager->searchWord, sizeof(m_editorManager->searchWord), ImGuiInputTextFlags_EnterReturnsTrue)) {
            m_editorManager->FindNext();
        }

        ImGui::SameLine();
        if (ImGui::Button("Next")) {
            m_editorManager->FindNext();
        }

        ImGui::SameLine();
        ImGui::Text("Replace:");
        ImGui::SameLine();
        ImGui::SetNextItemWidth(180);
        ImGui::InputText("##replaceInput", m_editorManager->replaceWord, sizeof(m_editorManager->replaceWord));

        ImGui::SameLine();
        if (ImGui::Button("Replace")) {
            m_editorManager->ReplaceCurrent();
        }
        ImGui::SameLine();
        if (ImGui::Button("All")) {
            m_editorManager->ReplaceAll();
        }

        ImGui::SameLine();
        ImGui::Checkbox("Match Case", &m_editorManager->searchMatchCase);

        ImGui::SameLine();
        if (ImGui::Button("X")) {
            m_editorManager->showSearchBar = false;
        }

        ImGui::EndChild();
        ImGui::PopStyleColor();
        ImGui::Separator();
    }

    // Tab bar
    if (m_editorManager->GetTabCount() > 0) {
        if (ImGui::BeginTabBar("EditorTabs", ImGuiTabBarFlags_Reorderable | ImGuiTabBarFlags_AutoSelectNewTabs)) {
            for (int i = 0; i < static_cast<int>(m_editorManager->GetTabCount()); ++i) {
                auto* tab = m_editorManager->GetTabs()[i].get();
                std::string tabTitle = tab->name + (tab->isDirty ? " *" : "") + "###tab_" + std::to_string(i);

                bool open = true;
                ImGuiTabItemFlags tabFlags = (i == m_editorManager->GetActiveTabIndex()) ? ImGuiTabItemFlags_SetSelected : 0;
                if (ImGui::BeginTabItem(tabTitle.c_str(), &open, tabFlags)) {
                    m_editorManager->SetActiveTabIndex(i);
                    ImGui::EndTabItem();
                }

                if (!open) {
                    m_editorManager->CloseTab(i);
                    break;
                }
            }
            ImGui::EndTabBar();
        }

        auto* activeTab = m_editorManager->GetActiveTab();
        if (activeTab && activeTab->editor) {
            // Track dirty state
            if (activeTab->editor->CanUndo() && !activeTab->isDirty) {
                if (activeTab->editor->GetText() != activeTab->lastSavedText) {
                    activeTab->isDirty = true;
                }
            }

            // Render TextEditor
            activeTab->editor->Render("##codeEditor", ImVec2(0, 0), false);
        }
    } else {
        ImGui::Spacing();
        ImGui::TextDisabled("No files open. Press Ctrl+N to create a new file or select a file from Explorer.");
    }

    ImGui::End();
}

void AppWindow::RenderUI() {
    // DockSpace setup over full window
    ImGuiViewport* viewport = ImGui::GetMainViewport();
    ImGuiID dockspaceId = ImGui::GetID("MainDockSpace");

    ImGui::DockSpaceOverViewport(dockspaceId, viewport, ImGuiDockNodeFlags_PassthruCentralNode);

    if (m_firstFrame) {
        m_firstFrame = false;

        ImGui::DockBuilderRemoveNode(dockspaceId);
        ImGui::DockBuilderAddNode(dockspaceId, ImGuiDockNodeFlags_DockSpace);
        ImGui::DockBuilderSetNodeSize(dockspaceId, viewport->Size);

        ImGuiID dockMain = dockspaceId;
        ImGuiID dockBottom = ImGui::DockBuilderSplitNode(dockMain, ImGuiDir_Down, 0.32f, nullptr, &dockMain);
        ImGuiID dockLeft = ImGui::DockBuilderSplitNode(dockMain, ImGuiDir_Left, 0.22f, nullptr, &dockMain);

        ImGui::DockBuilderDockWindow("EXPLORER", dockLeft);
        ImGui::DockBuilderDockWindow("EDITOR", dockMain);
        ImGui::DockBuilderDockWindow("TERMINAL / EXECUTION", dockBottom);

        ImGui::DockBuilderFinish(dockspaceId);
    }

    RenderMenuBar();
    m_fileTreePanel->Render();
    RenderEditorArea();
    m_terminalPanel->Render();
    m_statusBar->Render();

    // About Dialog
    if (m_showAboutDialog) {
        ImGui::OpenPopup("About LiteCode");
    }
    if (ImGui::BeginPopupModal("About LiteCode", &m_showAboutDialog, ImGuiWindowFlags_AlwaysAutoResize)) {
        ImGui::Text("LiteCode - Ultra-Lightweight Code Editor");
        ImGui::Text("Architecture: C++20 + Dear ImGui + OpenGL 3.3 + GLFW");
        ImGui::Separator();
        ImGui::Text("Principles:");
        ImGui::BulletText("Strictly NO AI features, background daemons, or telemetry");
        ImGui::BulletText("Zero extension-host bloat - 100%% deterministic native speed");
        ImGui::BulletText("Ultra-low memory footprint (~50-80 MB active RAM)");
        ImGui::BulletText("Cross-platform asynchronous process execution and streaming");
        ImGui::Separator();
        if (ImGui::Button("Close", ImVec2(100, 26))) {
            m_showAboutDialog = false;
            ImGui::CloseCurrentPopup();
        }
        ImGui::EndPopup();
    }
}

void AppWindow::Run() {
    while (!glfwWindowShouldClose(m_window)) {
        // Wait up to 16ms for events (yielding CPU to prevent 100% idle core usage)
        glfwWaitEventsTimeout(0.016);

        ImGui_ImplOpenGL3_NewFrame();
        ImGui_ImplGlfw_NewFrame();
        ImGui::NewFrame();

        HandleKeyboardShortcuts();
        RenderUI();

        ImGui::Render();
        int display_w, display_h;
        glfwGetFramebufferSize(m_window, &display_w, &display_h);
        glViewport(0, 0, display_w, display_h);
        glClearColor(0.12f, 0.12f, 0.12f, 1.0f);
        glClear(GL_COLOR_BUFFER_BIT);

        ImGui_ImplOpenGL3_RenderDrawData(ImGui::GetDrawData());
        glfwSwapBuffers(m_window);
    }
}

void AppWindow::Shutdown() {
    if (m_processRunner) {
        m_processRunner->Stop();
    }

    if (m_window) {
        ImGui_ImplOpenGL3_Shutdown();
        ImGui_ImplGlfw_Shutdown();
        ImGui::DestroyContext();

        glfwDestroyWindow(m_window);
        m_window = nullptr;
        glfwTerminate();
    }
}

} // namespace LiteCode
