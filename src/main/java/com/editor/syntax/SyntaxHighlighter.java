package com.editor.syntax;

import org.fxmisc.richtext.model.StyleSpans;
import org.fxmisc.richtext.model.StyleSpansBuilder;

import java.util.Collection;
import java.util.Collections;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Contract for a syntax highlighter that maps source text to RichTextFX style spans.
 *
 * <p>Implementations must be stateless and thread-safe — {@code computeHighlighting}
 * may be called from a background thread (RichTextFX's async subscription).
 *
 * <h3>CSS class names produced:</h3>
 * The CSS classes returned in the style spans must match selectors defined in
 * {@code dark-theme.css}:
 * <ul>
 *   <li>{@code keyword} — language reserved words</li>
 *   <li>{@code type} — CamelCase type/class identifiers</li>
 *   <li>{@code string} — string and character literals</li>
 *   <li>{@code comment} — line/block comments</li>
 *   <li>{@code number} — numeric literals</li>
 *   <li>{@code annotation} — annotations / decorators</li>
 *   <li>{@code method} — method/function call identifiers</li>
 *   <li>{@code paren} / {@code brace} / {@code bracket} — bracket tokens</li>
 *   <li>{@code semicolon} — statement terminators</li>
 * </ul>
 */
public interface SyntaxHighlighter {

    /**
     * Computes syntax-highlighting style spans for the given source text.
     *
     * @param sourceText the complete current text of the editor buffer
     * @return a {@link StyleSpans} covering the entire length of {@code sourceText};
     *         must never be null and must have total length equal to {@code sourceText.length()}
     */
    StyleSpans<Collection<String>> computeHighlighting(String sourceText);

    // ── Default factory method ────────────────────────────────────────────────

    /**
     * Returns a single-span result covering the entire text with no highlight.
     * Useful as a fallback for empty text or unsupported content.
     *
     * @param length the length of the source text
     * @return a flat, unstyled span set
     */
    static StyleSpans<Collection<String>> plainSpans(int length) {
        StyleSpansBuilder<Collection<String>> b = new StyleSpansBuilder<>();
        b.add(Collections.singleton("plain-text"), Math.max(length, 0));
        return b.create();
    }
}
