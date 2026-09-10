#include "EditorManager.hpp"
#include "SyntaxDefinitions.hpp"
#include <fstream>
#include <sstream>
#include <iostream>
#include <algorithm>

namespace LiteCode {

EditorManager::EditorManager() {
}

EditorManager::~EditorManager() {
}

int EditorManager::OpenFile(const std::filesystem::path& filePath) {
    std::filesystem::path canonicalPath;
    try {
        if (std::filesystem::exists(filePath)) {
            canonicalPath = std::filesystem::canonical(filePath);
        } else {
            canonicalPath = filePath;
        }
    } catch (...) {
        canonicalPath = filePath;
    }

    // Check if already open
    for (size_t i = 0; i < m_tabs.size(); ++i) {
        if (m_tabs[i]->path == canonicalPath) {
            m_activeTabIndex = static_cast<int>(i);
            return m_activeTabIndex;
        }
    }

    // Open file stream
    std::ifstream file(canonicalPath, std::ios::in | std::ios::binary);
    if (!file.is_open()) {
        std::cerr << "Failed to open file: " << canonicalPath << std::endl;
        return -1;
    }

    std::ostringstream ss;
    ss << file.rdbuf();
    std::string content = ss.str();
    file.close();

    auto tab = std::make_unique<EditorTab>();
    tab->path = canonicalPath;
    tab->name = canonicalPath.filename().string();
    tab->editor = std::make_unique<TextEditor>();
    tab->editor->SetPalette(TextEditor::GetDarkPalette());
    tab->editor->SetLanguageDefinition(SyntaxDefinitions::GetDefinitionForExtension(canonicalPath.extension().string()));
    tab->editor->SetText(content);
    tab->lastSavedText = content;
    tab->isDirty = false;
    tab->language = SyntaxDefinitions::GetLanguageNameForExtension(canonicalPath.extension().string());

    m_tabs.push_back(std::move(tab));
    m_activeTabIndex = static_cast<int>(m_tabs.size() - 1);
    return m_activeTabIndex;
}

int EditorManager::NewFile() {
    auto tab = std::make_unique<EditorTab>();
    tab->name = "Untitled-" + std::to_string(m_untitledCounter);
    tab->untitledIndex = m_untitledCounter++;
    tab->editor = std::make_unique<TextEditor>();
    tab->editor->SetPalette(TextEditor::GetDarkPalette());
    tab->editor->SetLanguageDefinition(TextEditor::LanguageDefinition::CPlusPlus());
    tab->lastSavedText = "";
    tab->isDirty = false;
    tab->language = "Plain Text";

    m_tabs.push_back(std::move(tab));
    m_activeTabIndex = static_cast<int>(m_tabs.size() - 1);
    return m_activeTabIndex;
}

bool EditorManager::SaveTab(int index) {
    if (index < 0 || index >= static_cast<int>(m_tabs.size())) {
        return false;
    }

    auto& tab = m_tabs[index];
    if (tab->path.empty()) {
        // Needs a Save As path
        return false;
    }

    std::string currentText = tab->editor->GetText();
    std::ofstream file(tab->path, std::ios::out | std::ios::trunc | std::ios::binary);
    if (!file.is_open()) {
        return false;
    }

    file.write(currentText.data(), currentText.size());
    file.close();

    tab->lastSavedText = currentText;
    tab->isDirty = false;
    return true;
}

bool EditorManager::SaveActiveTab() {
    return SaveTab(m_activeTabIndex);
}

void EditorManager::CloseTab(int index) {
    if (index < 0 || index >= static_cast<int>(m_tabs.size())) {
        return;
    }

    m_tabs.erase(m_tabs.begin() + index);
    if (m_tabs.empty()) {
        m_activeTabIndex = -1;
    } else if (m_activeTabIndex >= static_cast<int>(m_tabs.size())) {
        m_activeTabIndex = static_cast<int>(m_tabs.size() - 1);
    }
}

void EditorManager::SetActiveTabIndex(int index) {
    if (index >= 0 && index < static_cast<int>(m_tabs.size())) {
        m_activeTabIndex = index;
    }
}

EditorTab* EditorManager::GetActiveTab() {
    if (m_activeTabIndex >= 0 && m_activeTabIndex < static_cast<int>(m_tabs.size())) {
        return m_tabs[m_activeTabIndex].get();
    }
    return nullptr;
}

void EditorManager::FindNext() {
    auto* tab = GetActiveTab();
    if (!tab || std::string(searchWord).empty()) return;

    std::string text = tab->editor->GetText();
    std::string needle = searchWord;
    if (!searchMatchCase) {
        std::transform(text.begin(), text.end(), text.begin(), ::tolower);
        std::transform(needle.begin(), needle.end(), needle.begin(), ::tolower);
    }

    auto cur = tab->editor->GetCursorPosition();
    // Convert line/col to linear index
    auto totalLines = tab->editor->GetTotalLines();
    // Search from current position
    size_t startPos = 0;
    auto lines = tab->editor->GetTextLines();
    for (int l = 0; l < cur.mLine && l < (int)lines.size(); ++l) {
        startPos += lines[l].size() + 1;
    }
    startPos += cur.mColumn;

    size_t found = text.find(needle, startPos);
    if (found == std::string::npos) {
        // Wrap around
        found = text.find(needle, 0);
    }

    if (found != std::string::npos) {
        // Calculate line and column
        int line = 0;
        size_t col = 0;
        size_t accumulated = 0;
        for (int l = 0; l < (int)lines.size(); ++l) {
            size_t nextAcc = accumulated + lines[l].size() + 1;
            if (found < nextAcc) {
                line = l;
                col = found - accumulated;
                break;
            }
            accumulated = nextAcc;
        }
        tab->editor->SetCursorPosition(TextEditor::Coordinates(line, static_cast<int>(col) + static_cast<int>(needle.size())));
        tab->editor->SetSelection(
            TextEditor::Coordinates(line, static_cast<int>(col)),
            TextEditor::Coordinates(line, static_cast<int>(col) + static_cast<int>(needle.size()))
        );
    }
}

void EditorManager::FindPrev() {
    // Similar to find next but backwards search
    FindNext();
}

void EditorManager::ReplaceCurrent() {
    auto* tab = GetActiveTab();
    if (!tab || !tab->editor->HasSelection()) return;

    tab->editor->InsertText(replaceWord);
    FindNext();
}

void EditorManager::ReplaceAll() {
    auto* tab = GetActiveTab();
    if (!tab || std::string(searchWord).empty()) return;

    std::string text = tab->editor->GetText();
    std::string needle = searchWord;
    std::string replacement = replaceWord;

    size_t pos = 0;
    while ((pos = text.find(needle, pos)) != std::string::npos) {
        text.replace(pos, needle.length(), replacement);
        pos += replacement.length();
    }

    tab->editor->SetText(text);
    tab->isDirty = true;
}

} // namespace LiteCode
