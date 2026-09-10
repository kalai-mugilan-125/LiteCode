#include "TerminalPanel.hpp"
#include "editor/EditorManager.hpp"
#include "imgui.h"
#include <fstream>
#include <sstream>
#include <iostream>
#include <algorithm>

namespace LiteCode {

TerminalPanel::TerminalPanel(EditorManager& editorManager, ProcessRunner& processRunner)
    : m_editorManager(editorManager), m_processRunner(processRunner)
{
    LoadLanguageConfig("languages.json");
}

TerminalPanel::~TerminalPanel() {
}

void TerminalPanel::LoadLanguageConfig(const std::filesystem::path& configPath) {
    // Default fallback configurations
    m_languageConfigs[".py"] = {"Python", {".py"}, "python -u \"%FILE%\"", "%DIR%"};
    m_languageConfigs[".cpp"] = {"C++", {".cpp", ".cc"}, "g++ \"%FILE%\" -std=c++20 -o \"%OUT%\" && \"%OUT%\"", "%DIR%"};
    m_languageConfigs[".c"] = {"C", {".c"}, "gcc \"%FILE%\" -o \"%OUT%\" && \"%OUT%\"", "%DIR%"};
    m_languageConfigs[".js"] = {"JavaScript", {".js"}, "node \"%FILE%\"", "%DIR%"};
    m_languageConfigs[".ts"] = {"TypeScript", {".ts"}, "npx ts-node \"%FILE%\"", "%DIR%"};
    m_languageConfigs[".java"] = {"Java", {".java"}, "javac \"%FILE%\" && java -cp \"%DIR%\" \"%CLASS%\"", "%DIR%"};
    m_languageConfigs[".rs"] = {"Rust", {".rs"}, "rustc \"%FILE%\" -o \"%OUT%\" && \"%OUT%\"", "%DIR%"};
    m_languageConfigs[".go"] = {"Go", {".go"}, "go run \"%FILE%\"", "%DIR%"};

    if (!std::filesystem::exists(configPath)) {
        return;
    }

    // Basic JSON parser or lines can be read if needed;
    // For now the defaults handle all standard languages, and we can read custom JSON if present
    std::ifstream file(configPath);
    if (!file.is_open()) return;

    // Simple manual key parser for languages.json
    std::string line;
    std::string currentLang;
    while (std::getline(file, line)) {
        if (line.find("\"command\":") != std::string::npos) {
            size_t start = line.find('"', line.find(':') + 1);
            size_t end = line.rfind('"');
            if (start != std::string::npos && end != std::string::npos && end > start) {
                std::string cmd = line.substr(start + 1, end - start - 1);
                // unescape quotes
                size_t q = 0;
                while ((q = cmd.find("\\\"", q)) != std::string::npos) {
                    cmd.replace(q, 2, "\"");
                    q += 1;
                }
                if (!currentLang.empty()) {
                    m_languageConfigs[currentLang].command = cmd;
                }
            }
        } else if (line.find("\"extensions\":") != std::string::npos) {
            size_t bracketOpen = line.find('[');
            size_t bracketClose = line.find(']');
            if (bracketOpen != std::string::npos && bracketClose != std::string::npos) {
                std::string exts = line.substr(bracketOpen + 1, bracketClose - bracketOpen - 1);
                size_t p = 0;
                while ((p = exts.find('"', p)) != std::string::npos) {
                    size_t p2 = exts.find('"', p + 1);
                    if (p2 == std::string::npos) break;
                    std::string ext = exts.substr(p + 1, p2 - p - 1);
                    currentLang = ext;
                    p = p2 + 1;
                }
            }
        }
    }
}

std::string TerminalPanel::ResolveCommand(const std::string& templateCmd, const std::filesystem::path& filePath) {
    std::string result = templateCmd;
    std::string fileStr = filePath.string();
    std::string dirStr = filePath.parent_path().string();
    if (dirStr.empty()) dirStr = ".";

#ifdef _WIN32
    std::string outStr = (filePath.parent_path() / (filePath.stem().string() + ".exe")).string();
#else
    std::string outStr = (filePath.parent_path() / filePath.stem().string()).string();
#endif

    std::string classStr = filePath.stem().string();

    auto replaceAll = [](std::string& str, const std::string& from, const std::string& to) {
        size_t start_pos = 0;
        while ((start_pos = str.find(from, start_pos)) != std::string::npos) {
            str.replace(start_pos, from.length(), to);
            start_pos += to.length();
        }
    };

    replaceAll(result, "%FILE%", fileStr);
    replaceAll(result, "%DIR%", dirStr);
    replaceAll(result, "%OUT%", outStr);
    replaceAll(result, "%CLASS%", classStr);

    return result;
}

void TerminalPanel::RunActiveFile() {
    auto* tab = m_editorManager.GetActiveTab();
    if (!tab) return;

    // Save active tab before running
    m_editorManager.SaveActiveTab();

    if (tab->path.empty()) {
        std::cerr << "Cannot run untitled file. Please save it first." << std::endl;
        return;
    }

    std::string ext = tab->path.extension().string();
    std::transform(ext.begin(), ext.end(), ext.begin(), ::tolower);

    auto it = m_languageConfigs.find(ext);
    if (it == m_languageConfigs.end()) {
        std::cerr << "No runner configured for extension: " << ext << std::endl;
        return;
    }

    std::string cmd = ResolveCommand(it->second.command, tab->path);
    std::string workDir = tab->path.parent_path().string();

    m_processRunner.Start(cmd, workDir);
}

void TerminalPanel::StopExecution() {
    m_processRunner.Stop();
}

void TerminalPanel::Render() {
    ImGui::Begin("TERMINAL / EXECUTION", nullptr, ImGuiWindowFlags_None);

    bool isRunning = m_processRunner.IsRunning();

    // Top control bar
    if (isRunning) {
        ImGui::BeginDisabled();
        ImGui::Button("[ Run ]", ImVec2(80, 24));
        ImGui::EndDisabled();

        ImGui::SameLine();
        ImGui::PushStyleColor(ImGuiCol_Button, ImVec4(0.85f, 0.25f, 0.25f, 1.0f));
        ImGui::PushStyleColor(ImGuiCol_ButtonHovered, ImVec4(0.95f, 0.35f, 0.35f, 1.0f));
        if (ImGui::Button("[ Stop ]", ImVec2(80, 24))) {
            StopExecution();
        }
        ImGui::PopStyleColor(2);

        ImGui::SameLine();
        ImGui::TextColored(ImVec4(0.3f, 0.8f, 1.0f, 1.0f), "Running... (%.1fs)", m_processRunner.GetExecutionDurationSeconds());
    } else {
        ImGui::PushStyleColor(ImGuiCol_Button, ImVec4(0.20f, 0.65f, 0.35f, 1.0f));
        ImGui::PushStyleColor(ImGuiCol_ButtonHovered, ImVec4(0.25f, 0.75f, 0.40f, 1.0f));
        if (ImGui::Button("[ Run ]", ImVec2(80, 24))) {
            RunActiveFile();
        }
        ImGui::PopStyleColor(2);

        ImGui::SameLine();
        ImGui::BeginDisabled();
        ImGui::Button("[ Stop ]", ImVec2(80, 24));
        ImGui::EndDisabled();

        ImGui::SameLine();
        ImGui::TextDisabled("Idle");
    }

    ImGui::SameLine();
    if (ImGui::Button("Clear", ImVec2(65, 24))) {
        m_processRunner.ClearOutput();
    }

    ImGui::SameLine();
    ImGui::Checkbox("Auto-scroll", &m_autoScroll);

    // Custom command input field
    ImGui::SameLine();
    ImGui::SetNextItemWidth(260);
    bool runCustom = ImGui::InputTextWithHint("##cmdInput", "Execute custom command...", m_customCommandInput, sizeof(m_customCommandInput), ImGuiInputTextFlags_EnterReturnsTrue);
    ImGui::SameLine();
    if (ImGui::Button("Execute") || runCustom) {
        if (std::string(m_customCommandInput).length() > 0) {
            auto* tab = m_editorManager.GetActiveTab();
            std::string workDir = (tab && !tab->path.empty()) ? tab->path.parent_path().string() : "";
            m_processRunner.Start(m_customCommandInput, workDir);
            m_customCommandInput[0] = '\0';
        }
    }

    ImGui::Separator();

    // Output scroll area
    ImGui::BeginChild("TerminalOutputRegion", ImVec2(0, 0), false, ImGuiWindowFlags_HorizontalScrollbar);

    auto outputs = m_processRunner.GetAllOutput();
    for (const auto& line : outputs) {
        switch (line.type) {
            case OutputType::Command:
                ImGui::TextColored(ImVec4(0.22f, 0.74f, 0.97f, 1.0f), "%s", line.text.c_str());
                break;
            case OutputType::Stderr:
                ImGui::TextColored(ImVec4(0.97f, 0.44f, 0.44f, 1.0f), "%s", line.text.c_str());
                break;
            case OutputType::SystemInfo:
                ImGui::TextColored(ImVec4(0.98f, 0.75f, 0.18f, 1.0f), "%s", line.text.c_str());
                break;
            case OutputType::Stdout:
            default:
                ImGui::TextUnformatted(line.text.c_str());
                break;
        }
    }

    if (m_autoScroll && ImGui::GetScrollY() >= ImGui::GetScrollMaxY()) {
        ImGui::SetScrollHereY(1.0f);
    }

    ImGui::EndChild();
    ImGui::End();
}

} // namespace LiteCode
