#pragma once

#include "TextEditor.h"
#include <string>

namespace LiteCode {

class SyntaxDefinitions {
public:
    static const TextEditor::LanguageDefinition& Python();
    static const TextEditor::LanguageDefinition& JavaScript();
    static const TextEditor::LanguageDefinition& Java();
    static const TextEditor::LanguageDefinition& Rust();
    static const TextEditor::LanguageDefinition& Go();

    // Map file extension to appropriate LanguageDefinition
    static const TextEditor::LanguageDefinition& GetDefinitionForExtension(const std::string& extension);
    static std::string GetLanguageNameForExtension(const std::string& extension);
};

} // namespace LiteCode
