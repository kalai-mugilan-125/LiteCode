#pragma once

#include "exec/ProcessRunner.hpp"
#include <string>
#include <filesystem>
#include <map>

namespace LiteCode {

class EditorManager;

struct LanguageCommand {
    std::string name;
    std::vector<std::string> extensions;
    std::string command;
    std::string workingDir;
};

class TerminalPanel {
public:
    TerminalPanel(EditorManager& editorManager, ProcessRunner& processRunner);
    ~TerminalPanel();

    void Render();

    // Execute active file using configured compiler/interpreter
    void RunActiveFile();
    void StopExecution();

    void LoadLanguageConfig(const std::filesystem::path& configPath);

private:
    std::string ResolveCommand(const std::string& templateCmd, const std::filesystem::path& filePath);

    EditorManager& m_editorManager;
    ProcessRunner& m_processRunner;

    bool m_autoScroll{true};
    char m_customCommandInput[512]{""};

    std::map<std::string, LanguageCommand> m_languageConfigs;
};

} // namespace LiteCode
