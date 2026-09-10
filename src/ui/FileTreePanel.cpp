#include "FileTreePanel.hpp"
#include "editor/EditorManager.hpp"
#include "imgui.h"
#include <iostream>
#include <algorithm>

namespace LiteCode {

FileTreePanel::FileTreePanel(EditorManager& editorManager)
    : m_editorManager(editorManager), m_rootPath(std::filesystem::current_path())
{
    m_ignoredNames = {
        ".git", ".svn", "build", "third_party", ".vscode", ".idea",
        "__pycache__", "node_modules", "target", "bin", "obj", "tools"
    };
}

FileTreePanel::~FileTreePanel() {
}

void FileTreePanel::SetRootPath(const std::filesystem::path& rootPath) {
    try {
        if (std::filesystem::exists(rootPath) && std::filesystem::is_directory(rootPath)) {
            m_rootPath = std::filesystem::canonical(rootPath);
        }
    } catch (...) {
        m_rootPath = rootPath;
    }
}

void FileTreePanel::Refresh() {
    // Tree re-iterates dynamically on each frame
}

bool FileTreePanel::ShouldIgnore(const std::filesystem::path& path) const {
    std::string filename = path.filename().string();
    if (filename.empty()) return true;
    for (const auto& ignored : m_ignoredNames) {
        if (filename == ignored) return true;
    }
    return false;
}

void FileTreePanel::Render() {
    ImGui::Begin("EXPLORER", nullptr, ImGuiWindowFlags_None);

    ImGui::TextDisabled("WORKSPACE: %s", m_rootPath.filename().string().c_str());
    ImGui::Separator();

    if (ImGui::Button("New File", ImVec2(75, 24))) {
        m_editorManager.NewFile();
    }
    ImGui::SameLine();
    if (ImGui::Button("Refresh", ImVec2(70, 24))) {
        Refresh();
    }

    ImGui::Separator();
    ImGui::Spacing();

    try {
        if (std::filesystem::exists(m_rootPath) && std::filesystem::is_directory(m_rootPath)) {
            RenderDirectory(m_rootPath);
        } else {
            ImGui::TextColored(ImVec4(1.0f, 0.4f, 0.4f, 1.0f), "Invalid workspace directory.");
        }
    } catch (const std::exception& e) {
        ImGui::TextColored(ImVec4(1.0f, 0.4f, 0.4f, 1.0f), "FS Error: %s", e.what());
    }

    ImGui::End();
}

void FileTreePanel::RenderDirectory(const std::filesystem::path& dirPath) {
    std::vector<std::filesystem::path> subdirs;
    std::vector<std::filesystem::path> files;

    try {
        for (const auto& entry : std::filesystem::directory_iterator(dirPath)) {
            if (ShouldIgnore(entry.path())) continue;

            if (entry.is_directory()) {
                subdirs.push_back(entry.path());
            } else if (entry.is_regular_file()) {
                files.push_back(entry.path());
            }
        }
    } catch (...) {
        return;
    }

    // Sort alphabetically
    std::sort(subdirs.begin(), subdirs.end());
    std::sort(files.begin(), files.end());

    // Render folders first
    for (const auto& subdir : subdirs) {
        std::string folderName = "[D] " + subdir.filename().string();
        ImGuiTreeNodeFlags flags = ImGuiTreeNodeFlags_OpenOnArrow | ImGuiTreeNodeFlags_SpanAvailWidth;
        bool nodeOpen = ImGui::TreeNodeEx(folderName.c_str(), flags);
        if (nodeOpen) {
            RenderDirectory(subdir);
            ImGui::TreePop();
        }
    }

    // Render files
    for (const auto& file : files) {
        std::string fileName = "  " + file.filename().string();
        bool isSelected = false;

        auto* activeTab = m_editorManager.GetActiveTab();
        if (activeTab && activeTab->path == file) {
            isSelected = true;
        }

        if (ImGui::Selectable(fileName.c_str(), isSelected, ImGuiSelectableFlags_AllowDoubleClick)) {
            m_editorManager.OpenFile(file);
        }
    }
}

} // namespace LiteCode
