#pragma once

#include <filesystem>
#include <string>
#include <vector>
#include <functional>

namespace LiteCode {

class EditorManager;

class FileTreePanel {
public:
    FileTreePanel(EditorManager& editorManager);
    ~FileTreePanel();

    void Render();

    void SetRootPath(const std::filesystem::path& rootPath);
    std::filesystem::path GetRootPath() const { return m_rootPath; }

    void Refresh();

private:
    void RenderDirectory(const std::filesystem::path& dirPath);
    bool ShouldIgnore(const std::filesystem::path& path) const;

    EditorManager& m_editorManager;
    std::filesystem::path m_rootPath;
    std::vector<std::string> m_ignoredNames;
};

} // namespace LiteCode
