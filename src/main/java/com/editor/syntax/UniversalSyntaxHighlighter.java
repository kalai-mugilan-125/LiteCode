package com.editor.syntax;

import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;

import java.util.Collection;
import java.util.Collections;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Universal multi-language syntax highlighter implementing {@link SyntaxHighlighter}.
 *
 * <p>Uses a single compiled regex with named capture groups to tokenize source text.
 * Token priorities (left to right): STRING → COMMENT → ANNOTATION → KEYWORD → TYPE → METHOD → NUMBER → PAREN → BRACE → BRACKET → SEMICOLON.
 *
 * <p>CSS class names produced match selectors in {@code dark-theme.css} exactly.
 * This class is <b>stateless and thread-safe</b>.
 *
 * <h3>Supported language keywords:</h3>
 * Java, Python, C/C++, JavaScript/TypeScript, Rust, Go, Kotlin.
 */
public final class UniversalSyntaxHighlighter implements SyntaxHighlighter {

    // ── Keyword lists ─────────────────────────────────────────────────────────

    private static final String[] KEYWORDS = {
        // Java
        "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char",
        "class", "const", "continue", "default", "do", "double", "else", "enum",
        "extends", "final", "finally", "float", "for", "goto", "if", "implements",
        "import", "instanceof", "int", "interface", "long", "native", "new",
        "package", "private", "protected", "public", "return", "short", "static",
        "strictfp", "super", "switch", "synchronized", "this", "throw", "throws",
        "transient", "try", "void", "volatile", "while",
        "record", "sealed", "permits", "var", "yield",
        // Shared / Common
        "true", "false", "null", "undefined", "None", "True", "False",
        // Python
        "and", "as", "async", "await", "def", "del", "elif", "except",
        "exec", "from", "global", "in", "is", "lambda", "nonlocal", "not",
        "or", "pass", "print", "raise", "with", "yield",
        // C/C++
        "auto", "delete", "explicit", "extern", "friend", "inline", "mutable",
        "namespace", "operator", "register", "reinterpret_cast", "sizeof",
        "static_cast", "struct", "template", "typedef", "typename", "union",
        "using", "virtual", "wchar_t",
        // Rust
        "fn", "let", "mut", "pub", "use", "mod", "trait", "impl", "where",
        "match", "move", "ref", "self", "Self", "type", "unsafe", "dyn", "crate",
        "extern", "loop", "in",
        // Go
        "chan", "func", "go", "goto", "map", "range", "select", "defer",
        // JavaScript / TypeScript
        "const", "let", "var", "function", "typeof", "instanceof", "of",
        "export", "from", "class", "extends", "super", "new", "delete",
        "void", "yield", "async", "await", "debugger",
        "declare", "namespace", "module", "type", "interface", "enum",
        "abstract", "readonly", "override", "keyof", "infer", "never", "unknown",
        // Kotlin
        "fun", "val", "when", "object", "companion", "data", "inner", "open",
        "override", "suspend", "coroutine", "reified", "inline", "crossinline",
        "noinline", "tailrec", "external", "expect", "actual", "init"
    };

    // ── Regex patterns ────────────────────────────────────────────────────────

    private static final String KEYWORD_PATTERN =
            "\\b(" + String.join("|", KEYWORDS) + ")\\b";

    /** Matches CamelCase identifiers (type/class names). Must come after KEYWORD. */
    private static final String TYPE_PATTERN      = "\\b[A-Z][a-zA-Z0-9_]*\\b";

    private static final String PAREN_PATTERN     = "[()]";
    private static final String BRACE_PATTERN     = "[{}]";
    private static final String BRACKET_PATTERN   = "[\\[\\]]";
    private static final String SEMICOLON_PATTERN = ";";

    /** Double-quoted, single-quoted, triple-quoted (Python), and template literals. */
    private static final String STRING_PATTERN =
            "\"\"\"[\\s\\S]*?\"\"\""          // Python triple-double
            + "|\\'\\'\\'[\\s\\S]*?\\'\\'\\'" // Python triple-single
            + "|\"([^\"\\\\]|\\\\.)*\""       // double-quoted
            + "|'([^'\\\\]|\\\\.)*'"          // single-quoted
            + "|`([^`\\\\]|\\\\.)*`";          // template literal (JS)

    /** Line comments (// #) and block comments (/* … * /). */
    private static final String COMMENT_PATTERN =
            "//[^\n]*"
            + "|/\\*(?:.|\\R)*?\\*/"
            + "|#[^\n]*";

    /** Number literals: integer, float, hex, binary. */
    private static final String NUMBER_PATTERN =
            "\\b(0[xX][0-9a-fA-F]+|0[bB][01]+|\\d+\\.?\\d*([eE][+-]?\\d+)?)\\b";

    /** @Annotation or @decorator. */
    private static final String ANNOTATION_PATTERN = "@[a-zA-Z_][a-zA-Z0-9_]*";

    /** Identifiers immediately followed by '(' — method/function calls. */
    private static final String METHOD_PATTERN = "\\b[a-zA-Z_][a-zA-Z0-9_]*(?=\\s*\\()";

    /** Variable and identifier names: visited, inStack, temp, sum, nodes, n, etc. */
    private static final String VARIABLE_PATTERN = "\\b[a-zA-Z_][a-zA-Z0-9_]*\\b";

    /** Operators: =, +, -, *, /, %, <, >, !, &, |, ^, ~, ? */
    private static final String OPERATOR_PATTERN = "[=+\\-*/%<>!&|^~?]";

    // ── Compiled master pattern ───────────────────────────────────────────────

    /*
     * Token priority: STRING and COMMENT come first so their content is never
     * incorrectly tokenized as keywords/types/etc.
     */
    private static final Pattern PATTERN = Pattern.compile(
            "(?<STRING>"        + STRING_PATTERN     + ")"
            + "|(?<COMMENT>"    + COMMENT_PATTERN    + ")"
            + "|(?<ANNOTATION>" + ANNOTATION_PATTERN + ")"
            + "|(?<KEYWORD>"    + KEYWORD_PATTERN    + ")"
            + "|(?<TYPE>"       + TYPE_PATTERN       + ")"
            + "|(?<METHOD>"     + METHOD_PATTERN     + ")"
            + "|(?<NUMBER>"     + NUMBER_PATTERN     + ")"
            + "|(?<VARIABLE>"   + VARIABLE_PATTERN   + ")"
            + "|(?<OPERATOR>"   + OPERATOR_PATTERN   + ")"
            + "|(?<PAREN>"      + PAREN_PATTERN      + ")"
            + "|(?<BRACE>"      + BRACE_PATTERN      + ")"
            + "|(?<BRACKET>"    + BRACKET_PATTERN    + ")"
            + "|(?<SEMICOLON>"  + SEMICOLON_PATTERN  + ")",
            Pattern.MULTILINE
    );

    // ── Singleton ─────────────────────────────────────────────────────────────

    /** Shared stateless instance — safe to use from multiple threads. */
    public static final UniversalSyntaxHighlighter INSTANCE = new UniversalSyntaxHighlighter();

    private UniversalSyntaxHighlighter() {}

    // ── SyntaxHighlighter implementation ─────────────────────────────────────

    @Override
    public StyleSpans<Collection<String>> computeHighlighting(String sourceText) {
        if (sourceText == null || sourceText.isEmpty()) {
            return SyntaxHighlighter.plainSpans(0);
        }

        Matcher matcher = PATTERN.matcher(sourceText);
        int lastEnd = 0;
        StyleSpansBuilder<Collection<String>> spansBuilder = new StyleSpansBuilder<>();

        while (matcher.find()) {
            // Gap before this match — unstyled plain text
            int gapLength = matcher.start() - lastEnd;
            if (gapLength > 0) {
                spansBuilder.add(Collections.singleton("plain-text"), gapLength);
            }

            // Determine which group matched
            String styleClass = resolveStyleClass(matcher);

            if (styleClass != null) {
                spansBuilder.add(Collections.singleton(styleClass), matcher.end() - matcher.start());
            } else {
                spansBuilder.add(Collections.singleton("plain-text"), matcher.end() - matcher.start());
            }

            lastEnd = matcher.end();
        }

        // Trailing unstyled text
        int trailingLength = sourceText.length() - lastEnd;
        if (trailingLength > 0) {
            spansBuilder.add(Collections.singleton("plain-text"), trailingLength);
        }

        return spansBuilder.create();
    }

    /** Maps the first non-null named group in the matcher to a CSS class name. */
    private static String resolveStyleClass(Matcher m) {
        if (m.group("STRING")     != null) return "string";
        if (m.group("COMMENT")    != null) return "comment";
        if (m.group("ANNOTATION") != null) return "annotation";
        if (m.group("KEYWORD")    != null) return "keyword";
        if (m.group("TYPE")       != null) return "type";
        if (m.group("METHOD")     != null) return "method";
        if (m.group("NUMBER")     != null) return "number";
        if (m.group("VARIABLE")   != null) return "variable";
        if (m.group("OPERATOR")   != null) return "operator";
        if (m.group("PAREN")      != null) return "paren";
        if (m.group("BRACE")      != null) return "brace";
        if (m.group("BRACKET")    != null) return "bracket";
        if (m.group("SEMICOLON")  != null) return "semicolon";
        return null;
    }
}
