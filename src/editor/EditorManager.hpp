#pragma once

#include "TextEditor.h"
#include <string>
#include <vector>
#include <memory>
#include <filesystem>

namespace LiteCode {

struct EditorTab {
    std::filesystem::path path;
    std::string name;
    std::unique_ptr<TextEditor> editor;
    bool isDirty{false};
    std::string language;
    std::string lastSavedText;
    int untitledIndex{-1};
};

class EditorManager {
public:
    EditorManager();
    ~EditorManager();

    int OpenFile(const std::filesystem::path& filePath);
    int NewFile();
    bool SaveTab(int index);
    bool SaveActiveTab();
    void CloseTab(int index);

    int GetActiveTabIndex() const { return m_activeTabIndex; }
    void SetActiveTabIndex(int index);
    EditorTab* GetActiveTab();

    const std::vector<std::unique_ptr<EditorTab>>& GetTabs() const { return m_tabs; }
    size_t GetTabCount() const { return m_tabs.size(); }

    // Search and replace state
    bool showSearchBar{false};
    char searchWord[256]{""};
    char replaceWord[256]{""};
    bool searchMatchCase{false};

    void FindNext();
    void FindPrev();
    void ReplaceCurrent();
    void ReplaceAll();

private:
    std::vector<std::unique_ptr<EditorTab>> m_tabs;
    int m_activeTabIndex{-1};
    int m_untitledCounter{1};
};

} // namespace LiteCode
