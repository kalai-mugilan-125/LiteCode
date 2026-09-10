#include "StatusBar.hpp"
#include "editor/EditorManager.hpp"
#include "imgui.h"

#ifdef _WIN32
#include <windows.h>
#include <psapi.h>
#else
#include <sys/resource.h>
#endif

namespace LiteCode {

StatusBar::StatusBar(EditorManager& editorManager)
    : m_editorManager(editorManager)
{
}

StatusBar::~StatusBar() {
}

double StatusBar::GetCurrentMemoryUsageMB() const {
#ifdef _WIN32
    PROCESS_MEMORY_COUNTERS pmc;
    if (GetProcessMemoryInfo(GetCurrentProcess(), &pmc, sizeof(pmc))) {
        return static_cast<double>(pmc.WorkingSetSize) / (1024.0 * 1024.0);
    }
#else
    struct rusage usage;
    if (getrusage(RUSAGE_SELF, &usage) == 0) {
        return static_cast<double>(usage.ru_maxrss) / 1024.0;
    }
#endif
    return 0.0;
}

void StatusBar::Render() {
    ImGuiViewport* viewport = ImGui::GetMainViewport();

    // Height of status bar
    float height = 24.0f;
    ImGui::SetNextWindowPos(ImVec2(viewport->Pos.x, viewport->Pos.y + viewport->Size.y - height));
    ImGui::SetNextWindowSize(ImVec2(viewport->Size.x, height));
    ImGui::SetNextWindowViewport(viewport->ID);

    ImGuiWindowFlags flags = ImGuiWindowFlags_NoDecoration |
                             ImGuiWindowFlags_NoInputs |
                             ImGuiWindowFlags_NoMove |
                             ImGuiWindowFlags_NoScrollWithMouse |
                             ImGuiWindowFlags_NoSavedSettings |
                             ImGuiWindowFlags_NoBringToFrontOnFocus;

    ImGui::PushStyleColor(ImGuiCol_WindowBg, ImVec4(0.0f, 0.48f, 0.8f, 1.0f)); // VS Code blue accent status bar
    ImGui::PushStyleVar(ImGuiStyleVar_WindowPadding, ImVec2(8.0f, 3.0f));

    if (ImGui::Begin("##StatusBar", nullptr, flags)) {
        auto* activeTab = m_editorManager.GetActiveTab();

        std::string lang = "Plain Text";
        std::string pos = "Ln 1, Col 1";
        if (activeTab && activeTab->editor) {
            lang = activeTab->language;
            auto cur = activeTab->editor->GetCursorPosition();
            pos = "Ln " + std::to_string(cur.mLine + 1) + ", Col " + std::to_string(cur.mColumn + 1);
        }

        double ramMB = GetCurrentMemoryUsageMB();
        float fps = ImGui::GetIO().Framerate;

        // Left items
        ImGui::Text("LiteCode");
        ImGui::SameLine();
        ImGui::TextDisabled("|");
        ImGui::SameLine();
        ImGui::Text("No-AI Mode: ACTIVE");

        // Right items
        char rightText[256];
        snprintf(rightText, sizeof(rightText), "%s   |   UTF-8   |   Spaces: 4   |   %s   |   RAM: %.1f MB   |   %.0f FPS",
                 pos.c_str(), lang.c_str(), ramMB, fps);

        float textWidth = ImGui::CalcTextSize(rightText).x;
        float rightPos = viewport->Size.x - textWidth - 16.0f;
        if (rightPos > ImGui::GetCursorPosX()) {
            ImGui::SameLine(rightPos);
        } else {
            ImGui::SameLine();
        }
        ImGui::TextUnformatted(rightText);
    }
    ImGui::End();

    ImGui::PopStyleVar();
    ImGui::PopStyleColor();
}

} // namespace LiteCode
