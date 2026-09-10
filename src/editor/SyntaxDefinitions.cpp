#include "SyntaxDefinitions.hpp"
#include <algorithm>

namespace LiteCode {

const TextEditor::LanguageDefinition& SyntaxDefinitions::Python() {
    static bool initialized = false;
    static TextEditor::LanguageDefinition lang;

    if (!initialized) {
        lang.mName = "Python";
        lang.mSingleLineComment = "#";
        lang.mCommentStart = "\"\"\"";
        lang.mCommentEnd = "\"\"\"";
        lang.mPreprocChar = '\0';
        lang.mAutoIndentation = true;

        static const char* const keywords[] = {
            "and", "as", "assert", "async", "await", "break", "class", "continue",
            "def", "del", "elif", "else", "except", "finally", "for", "from",
            "global", "if", "import", "in", "is", "lambda", "nonlocal", "not",
            "or", "pass", "raise", "return", "try", "while", "with", "yield",
            "True", "False", "None", "self", "match", "case"
        };
        for (auto& k : keywords) lang.mKeywords.insert(k);

        static const char* const identifiers[] = {
            "print", "len", "range", "str", "int", "float", "list", "dict", "set",
            "tuple", "type", "open", "input", "sum", "min", "max", "enumerate",
            "zip", "map", "filter", "isinstance", "super", "Exception", "ValueError"
        };
        for (auto& id : identifiers) {
            TextEditor::Identifier i;
            i.mDeclaration = "Built-in function";
            lang.mIdentifiers.insert(std::make_pair(std::string(id), i));
        }

        lang.mTokenRegexStrings.push_back(std::make_pair("(#.*)", TextEditor::PaletteIndex::Comment));
        lang.mTokenRegexStrings.push_back(std::make_pair("(\"\"\".*?\"\"\")", TextEditor::PaletteIndex::MultiLineComment));
        lang.mTokenRegexStrings.push_back(std::make_pair("('''.*?''')", TextEditor::PaletteIndex::MultiLineComment));
        lang.mTokenRegexStrings.push_back(std::make_pair("(\"[^\"\\\\]*(\\\\.[^\"\\\\]*)*\")", TextEditor::PaletteIndex::String));
        lang.mTokenRegexStrings.push_back(std::make_pair("('[^'\\\\]*(\\\\.[^'\\\\]*)*')", TextEditor::PaletteIndex::String));
        lang.mTokenRegexStrings.push_back(std::make_pair("([0-9]+(\\.[0-9]+)?)", TextEditor::PaletteIndex::Number));

        initialized = true;
    }
    return lang;
}

const TextEditor::LanguageDefinition& SyntaxDefinitions::JavaScript() {
    static bool initialized = false;
    static TextEditor::LanguageDefinition lang;

    if (!initialized) {
        lang.mName = "JavaScript";
        lang.mSingleLineComment = "//";
        lang.mCommentStart = "/*";
        lang.mCommentEnd = "*/";
        lang.mPreprocChar = '\0';
        lang.mAutoIndentation = true;

        static const char* const keywords[] = {
            "break", "case", "catch", "class", "const", "continue", "debugger",
            "default", "delete", "do", "else", "export", "extends", "finally",
            "for", "function", "if", "import", "in", "instanceof", "new", "return",
            "super", "switch", "this", "throw", "try", "typeof", "var", "void",
            "while", "with", "yield", "let", "static", "enum", "await", "async",
            "null", "true", "false", "undefined"
        };
        for (auto& k : keywords) lang.mKeywords.insert(k);

        static const char* const identifiers[] = {
            "console", "window", "document", "Math", "JSON", "Promise", "Array",
            "Object", "String", "Number", "Boolean", "RegExp", "Error", "Map", "Set"
        };
        for (auto& id : identifiers) {
            TextEditor::Identifier i;
            i.mDeclaration = "Standard Object";
            lang.mIdentifiers.insert(std::make_pair(std::string(id), i));
        }

        lang.mTokenRegexStrings.push_back(std::make_pair("(\"\"\"\".*\"\"\"\")", TextEditor::PaletteIndex::String));
        lang.mTokenRegexStrings.push_back(std::make_pair("(\"[^\"\\\\]*(\\\\.[^\"\\\\]*)*\")", TextEditor::PaletteIndex::String));
        lang.mTokenRegexStrings.push_back(std::make_pair("('([^'\\\\]*(\\\\.[^'\\\\]*)*)')", TextEditor::PaletteIndex::String));
        lang.mTokenRegexStrings.push_back(std::make_pair("(`([^`\\\\]*(\\\\.[^`\\\\]*)*)`)", TextEditor::PaletteIndex::String));
        lang.mTokenRegexStrings.push_back(std::make_pair("([0-9]+(\\.[0-9]+)?)", TextEditor::PaletteIndex::Number));

        initialized = true;
    }
    return lang;
}

const TextEditor::LanguageDefinition& SyntaxDefinitions::Java() {
    static bool initialized = false;
    static TextEditor::LanguageDefinition lang;

    if (!initialized) {
        lang.mName = "Java";
        lang.mSingleLineComment = "//";
        lang.mCommentStart = "/*";
        lang.mCommentEnd = "*/";
        lang.mPreprocChar = '@';
        lang.mAutoIndentation = true;

        static const char* const keywords[] = {
            "abstract", "assert", "boolean", "break", "byte", "case", "catch",
            "char", "class", "const", "continue", "default", "do", "double",
            "else", "enum", "extends", "final", "finally", "float", "for",
            "goto", "if", "implements", "import", "instanceof", "int",
            "interface", "long", "native", "new", "package", "private",
            "protected", "public", "return", "short", "static", "strictfp",
            "super", "switch", "synchronized", "this", "throw", "throws",
            "transient", "try", "void", "volatile", "while", "true", "false", "null",
            "record", "sealed", "var"
        };
        for (auto& k : keywords) lang.mKeywords.insert(k);

        static const char* const identifiers[] = {
            "String", "Integer", "Double", "Float", "Boolean", "System", "Object",
            "List", "ArrayList", "Map", "HashMap", "Set", "HashSet", "Thread"
        };
        for (auto& id : identifiers) {
            TextEditor::Identifier i;
            i.mDeclaration = "Standard Java Class";
            lang.mIdentifiers.insert(std::make_pair(std::string(id), i));
        }

        lang.mTokenRegexStrings.push_back(std::make_pair("(\"[^\"\\\\]*(\\\\.[^\"\\\\]*)*\")", TextEditor::PaletteIndex::String));
        lang.mTokenRegexStrings.push_back(std::make_pair("('([^'\\\\]*(\\\\.[^'\\\\]*)*)')", TextEditor::PaletteIndex::CharLiteral));
        lang.mTokenRegexStrings.push_back(std::make_pair("([0-9]+(\\.[0-9]+)?([fFdDlL])?)", TextEditor::PaletteIndex::Number));

        initialized = true;
    }
    return lang;
}

const TextEditor::LanguageDefinition& SyntaxDefinitions::Rust() {
    static bool initialized = false;
    static TextEditor::LanguageDefinition lang;

    if (!initialized) {
        lang.mName = "Rust";
        lang.mSingleLineComment = "//";
        lang.mCommentStart = "/*";
        lang.mCommentEnd = "*/";
        lang.mPreprocChar = '#';
        lang.mAutoIndentation = true;

        static const char* const keywords[] = {
            "as", "break", "const", "continue", "crate", "else", "enum", "extern",
            "false", "fn", "for", "if", "impl", "in", "let", "loop", "match", "mod",
            "move", "mut", "pub", "ref", "return", "self", "Self", "static", "struct",
            "super", "trait", "true", "type", "unsafe", "use", "where", "while",
            "async", "await", "dyn"
        };
        for (auto& k : keywords) lang.mKeywords.insert(k);

        static const char* const identifiers[] = {
            "i8", "i16", "i32", "i64", "i128", "isize",
            "u8", "u16", "u32", "u64", "u128", "usize",
            "f32", "f64", "bool", "char", "str", "String", "Vec", "Option", "Result",
            "Some", "None", "Ok", "Err", "println", "format", "panic"
        };
        for (auto& id : identifiers) {
            TextEditor::Identifier i;
            i.mDeclaration = "Rust Primitive/Type";
            lang.mIdentifiers.insert(std::make_pair(std::string(id), i));
        }

        lang.mTokenRegexStrings.push_back(std::make_pair("(\"[^\"\\\\]*(\\\\.[^\"\\\\]*)*\")", TextEditor::PaletteIndex::String));
        lang.mTokenRegexStrings.push_back(std::make_pair("([0-9]+(\\.[0-9]+)?)", TextEditor::PaletteIndex::Number));

        initialized = true;
    }
    return lang;
}

const TextEditor::LanguageDefinition& SyntaxDefinitions::Go() {
    static bool initialized = false;
    static TextEditor::LanguageDefinition lang;

    if (!initialized) {
        lang.mName = "Go";
        lang.mSingleLineComment = "//";
        lang.mCommentStart = "/*";
        lang.mCommentEnd = "*/";
        lang.mPreprocChar = '\0';
        lang.mAutoIndentation = true;

        static const char* const keywords[] = {
            "break", "default", "func", "interface", "select",
            "case", "defer", "go", "map", "struct",
            "chan", "else", "goto", "package", "switch",
            "const", "fallthrough", "if", "range", "type",
            "continue", "for", "import", "return", "var",
            "true", "false", "nil", "iota"
        };
        for (auto& k : keywords) lang.mKeywords.insert(k);

        static const char* const identifiers[] = {
            "bool", "byte", "complex64", "complex128", "error", "float32", "float64",
            "int", "int8", "int16", "int32", "int64", "rune", "string",
            "uint", "uint8", "uint16", "uint32", "uint64", "uintptr",
            "append", "cap", "close", "complex", "copy", "delete", "imag", "len",
            "make", "new", "panic", "print", "println", "real", "recover"
        };
        for (auto& id : identifiers) {
            TextEditor::Identifier i;
            i.mDeclaration = "Go Primitive/Builtin";
            lang.mIdentifiers.insert(std::make_pair(std::string(id), i));
        }

        lang.mTokenRegexStrings.push_back(std::make_pair("(\"[^\"\\\\]*(\\\\.[^\"\\\\]*)*\")", TextEditor::PaletteIndex::String));
        lang.mTokenRegexStrings.push_back(std::make_pair("(`[^`]*`)", TextEditor::PaletteIndex::String));
        lang.mTokenRegexStrings.push_back(std::make_pair("([0-9]+(\\.[0-9]+)?)", TextEditor::PaletteIndex::Number));

        initialized = true;
    }
    return lang;
}

const TextEditor::LanguageDefinition& SyntaxDefinitions::GetDefinitionForExtension(const std::string& ext) {
    std::string lower = ext;
    std::transform(lower.begin(), lower.end(), lower.begin(), ::tolower);

    if (lower == ".py" || lower == ".pyw") {
        return Python();
    } else if (lower == ".cpp" || lower == ".cxx" || lower == ".cc" || lower == ".hpp" || lower == ".h") {
        return TextEditor::LanguageDefinition::CPlusPlus();
    } else if (lower == ".c") {
        return TextEditor::LanguageDefinition::C();
    } else if (lower == ".js" || lower == ".mjs" || lower == ".ts" || lower == ".json") {
        return JavaScript();
    } else if (lower == ".java") {
        return Java();
    } else if (lower == ".rs") {
        return Rust();
    } else if (lower == ".go") {
        return Go();
    } else if (lower == ".lua") {
        return TextEditor::LanguageDefinition::Lua();
    } else if (lower == ".sql") {
        return TextEditor::LanguageDefinition::SQL();
    }

    return TextEditor::LanguageDefinition::CPlusPlus();
}

std::string SyntaxDefinitions::GetLanguageNameForExtension(const std::string& ext) {
    std::string lower = ext;
    std::transform(lower.begin(), lower.end(), lower.begin(), ::tolower);

    if (lower == ".py" || lower == ".pyw") return "Python";
    if (lower == ".cpp" || lower == ".cxx" || lower == ".cc" || lower == ".hpp" || lower == ".h") return "C++";
    if (lower == ".c") return "C";
    if (lower == ".js" || lower == ".mjs") return "JavaScript";
    if (lower == ".ts") return "TypeScript";
    if (lower == ".java") return "Java";
    if (lower == ".rs") return "Rust";
    if (lower == ".go") return "Go";
    if (lower == ".lua") return "Lua";
    if (lower == ".sql") return "SQL";
    if (lower == ".json") return "JSON";
    if (lower == ".md") return "Markdown";
    if (lower == ".txt") return "Plain Text";

    return "Plain Text";
}

} // namespace LiteCode
