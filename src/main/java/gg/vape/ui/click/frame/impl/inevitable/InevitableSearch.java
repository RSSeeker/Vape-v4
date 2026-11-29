package gg.vape.ui.click.frame.impl.inevitable;

import java.util.Locale;

/** Matching is presentation-only: it never changes a module's saved visibility. */
public final class InevitableSearch {
    private InevitableSearch() {}

    /** Search is the existing selected-block scanner; keep its saved identity. */
    public static String displayName(String name, String category) {
        if (name != null && name.equalsIgnoreCase("Search") && category != null
                && (category.equalsIgnoreCase("Render") || category.toLowerCase(Locale.ROOT).startsWith("render "))) {
            return "Block ESP";
        }
        return name == null ? "" : name;
    }

    public static boolean matches(String query, String name, String category) {
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        if (needle.isEmpty()) return true;
        String haystack = ((name == null ? "" : name) + " " + displayName(name, category) + " "
                + (category == null ? "" : category)).toLowerCase(Locale.ROOT);
        String compactHaystack = compact(haystack);
        for (String word : needle.split("\\s+")) {
            String compactWord = compact(word);
            if (!haystack.contains(word) && (compactWord.isEmpty() || !compactHaystack.contains(compactWord))) return false;
        }
        return true;
    }

    private static String compact(String text) {
        StringBuilder result = new StringBuilder(text.length());
        for (int offset = 0; offset < text.length();) {
            int codePoint = text.codePointAt(offset);
            if (Character.isLetterOrDigit(codePoint)) result.appendCodePoint(codePoint);
            offset += Character.charCount(codePoint);
        }
        return result.toString();
    }
}
