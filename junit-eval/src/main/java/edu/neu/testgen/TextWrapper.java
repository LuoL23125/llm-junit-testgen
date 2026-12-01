package edu.neu.testgen;

import java.util.ArrayList;
import java.util.List;

/**
 * Plain-text layout helpers: greedy word wrap, full justification, and truncation.
 *
 * <h2>Wrapping rules ({@link #wrap})</h2>
 * <ul>
 *   <li>The input is split into paragraphs on {@code '\n'}. Each input line is wrapped on its
 *       own, and an empty (or whitespace-only) input line produces one empty output line.</li>
 *   <li>Words are separated by runs of spaces and/or tabs. Output lines join words with a
 *       single space and never have leading or trailing spaces.</li>
 *   <li>Wrapping is greedy: a word goes on the current line if the line stays within
 *       {@code width} characters; otherwise a new line is started.</li>
 *   <li>A word longer than {@code width} is broken into pieces of exactly {@code width}
 *       characters (the last piece may be shorter). No hyphen is added. The last piece
 *       may be followed by more words on the same line.</li>
 *   <li>An empty string gives a list with one empty line.</li>
 * </ul>
 *
 * <h2>Justification rules ({@link #justify})</h2>
 * Lines are produced by {@link #wrap}. Then every line that is followed by another line
 * <b>of the same paragraph</b> and contains at least two words is padded to exactly
 * {@code width} characters by widening the gaps between words. Extra spaces are spread as
 * evenly as possible; when they do not divide evenly, the gaps on the <b>left</b> get one
 * more space. The last line of each paragraph and single-word lines are left as is.
 */
public final class TextWrapper {

    private TextWrapper() {
    }

    /**
     * Wraps {@code text} to lines of at most {@code width} characters.
     *
     * @throws IllegalArgumentException if {@code text} is null or {@code width < 1}
     */
    public static List<String> wrap(String text, int width) {
        List<String> lines = new ArrayList<>();
        for (List<String> paragraph : wrapParagraphs(text, width)) {
            lines.addAll(paragraph);
        }
        return lines;
    }

    /**
     * Wraps and fully justifies {@code text} (see class docs).
     *
     * @throws IllegalArgumentException if {@code text} is null or {@code width < 1}
     */
    public static List<String> justify(String text, int width) {
        List<String> result = new ArrayList<>();
        for (List<String> paragraph : wrapParagraphs(text, width)) {
            for (int i = 0; i < paragraph.size(); i++) {
                String line = paragraph.get(i);
                boolean lastOfParagraph = i == paragraph.size() - 1;
                result.add(lastOfParagraph ? line : padToWidth(line, width));
            }
        }
        return result;
    }

    /**
     * Shortens {@code s} to at most {@code maxLength} characters. If {@code s} is longer, it is
     * cut and {@code ellipsis} is appended so that the result is exactly {@code maxLength}
     * characters long. Strings that already fit are returned unchanged.
     *
     * @throws IllegalArgumentException if {@code s} or {@code ellipsis} is null,
     *                                  {@code maxLength < 0}, or the ellipsis is longer than
     *                                  {@code maxLength}
     */
    public static String truncate(String s, int maxLength, String ellipsis) {
        if (s == null || ellipsis == null) {
            throw new IllegalArgumentException("arguments must not be null");
        }
        if (maxLength < 0) {
            throw new IllegalArgumentException("maxLength must be >= 0: " + maxLength);
        }
        if (ellipsis.length() > maxLength) {
            throw new IllegalArgumentException("ellipsis is longer than maxLength");
        }
        if (s.length() <= maxLength) {
            return s;
        }
        return s.substring(0, maxLength - ellipsis.length()) + ellipsis;
    }

    private static List<List<String>> wrapParagraphs(String text, int width) {
        if (text == null) {
            throw new IllegalArgumentException("text must not be null");
        }
        if (width < 1) {
            throw new IllegalArgumentException("width must be >= 1: " + width);
        }
        List<List<String>> paragraphs = new ArrayList<>();
        for (String inputLine : text.split("\n", -1)) {
            paragraphs.add(wrapLine(inputLine, width));
        }
        return paragraphs;
    }

    private static List<String> wrapLine(String inputLine, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : inputLine.trim().split("[ \t]+")) {
            if (word.isEmpty()) {
                continue; // whitespace-only line
            }
            while (word.length() > width) {
                if (current.length() > 0) {
                    lines.add(current.toString());
                    current.setLength(0);
                }
                lines.add(word.substring(0, width));
                word = word.substring(width);
            }
            if (current.length() == 0) {
                current.append(word);
            } else if (current.length() + 1 + word.length() <= width) {
                current.append(' ').append(word);
            } else {
                lines.add(current.toString());
                current.setLength(0);
                current.append(word);
            }
        }
        lines.add(current.toString());
        return lines;
    }

    private static String padToWidth(String line, int width) {
        String[] words = line.split(" ");
        int gaps = words.length - 1;
        if (gaps == 0) {
            return line;
        }
        int lettersLength = line.length() - gaps;
        int totalSpaces = width - lettersLength;
        int base = totalSpaces / gaps;
        int extra = totalSpaces % gaps;
        StringBuilder sb = new StringBuilder(words[0]);
        for (int g = 0; g < gaps; g++) {
            int spaces = base + (g < extra ? 1 : 0);
            sb.append(" ".repeat(spaces)).append(words[g + 1]);
        }
        return sb.toString();
    }
}
