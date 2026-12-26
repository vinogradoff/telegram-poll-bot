package de.vinogradoff.telegrambot.chgk.poll.domain;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Fuzzy matching of user-typed words: any case, Cyrillic or Latin, umlauts, doubled letters and one typo.
 */
public final class Fuzzy {

  /** Keys this short (after normalizing) must match exactly: one edit would make them match too much. */
  private static final int SHORT_KEY = 5;

  private static final Map<Character, String> CYRILLIC_TO_LATIN = cyrillicToLatin();

  private Fuzzy() {
  }

  /**
   * Lowercases, folds umlauts, transliterates Cyrillic to Latin and collapses doubled letters
   * ("Оттоман" -> "otoman", "Bräuart" -> "brauart").
   */
  public static String normalize(String text) {
    var sb = new StringBuilder();
    var folded = text.toLowerCase(Locale.ROOT)
            .replace("ä", "a").replace("ö", "o").replace("ü", "u").replace("ß", "ss");
    for (char c : folded.toCharArray()) {
      sb.append(CYRILLIC_TO_LATIN.getOrDefault(c, String.valueOf(c)));
    }
    return sb.toString().replaceAll("([a-z])\\1+", "$1");
  }

  /** Normalized letters only, the form keys are compared in. */
  public static String letters(String text) {
    return normalize(text).replaceAll("[^a-z]", "");
  }

  /**
   * True if the word is the key with at most one typo (a wrong, missing, extra or swapped letter), in any case,
   * Cyrillic or Latin. With {@code allowEnding} it may also carry a short ending (Russian cases: "оттомане").
   * Compared both transliterated and as typed, so a swap of two Cyrillic letters is one typo ("пятнциа").
   */
  public static boolean matches(String word, String key, boolean allowEnding) {
    return matchesNormalized(letters(word), letters(key), allowEnding)
            || matchesNormalized(plain(word), plain(key), allowEnding);
  }

  /** Lowercase letters as typed (no transliteration), umlauts folded, doubled letters collapsed. */
  private static String plain(String text) {
    return text.toLowerCase(Locale.ROOT)
            .replace("ä", "a").replace("ö", "o").replace("ü", "u").replace("ß", "ss")
            .replaceAll("[^\\p{L}]", "")
            .replaceAll("(\\p{L})\\1+", "$1");
  }

  private static boolean matchesNormalized(String word, String k, boolean allowEnding) {
    if (word.isEmpty()) {
      return false;
    }
    if (k.length() <= SHORT_KEY) {
      return allowEnding ? word.startsWith(k) && word.length() - k.length() <= 2 : word.equals(k);
    }
    if (!allowEnding) {
      // a typo, but not the key plus extra letters ("завтрак" is not "завтра")
      return Math.abs(word.length() - k.length()) <= 1 && levenshtein(word, k) <= 1
              && !(word.length() > k.length() && word.startsWith(k));
    }
    if (word.length() < k.length() - 1) {
      return false;
    }
    for (int len = k.length() - 1; len <= Math.min(word.length(), k.length() + 1); len++) {
      // a longer word may only add a short ending, not be a different word that starts similarly
      if (levenshtein(word.substring(0, len), k) <= 1 && word.length() - len <= 2) {
        return true;
      }
    }
    return false;
  }

  /** Edit distance where swapping two neighbouring letters also counts as one typo ("пятнциа"). */
  static int levenshtein(String a, String b) {
    var d = new int[a.length() + 1][b.length() + 1];
    for (int i = 0; i <= a.length(); i++) d[i][0] = i;
    for (int j = 0; j <= b.length(); j++) d[0][j] = j;
    for (int i = 1; i <= a.length(); i++) {
      for (int j = 1; j <= b.length(); j++) {
        int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
        d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
        if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
          d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
        }
      }
    }
    return d[a.length()][b.length()];
  }

  private static Map<Character, String> cyrillicToLatin() {
    var cyr = "абвгдеёжзийклмнопрстуфхцчшщъыьэюя";
    String[] lat = {"a", "b", "v", "g", "d", "e", "e", "zh", "z", "i", "i", "k", "l", "m", "n", "o", "p", "r", "s",
            "t", "u", "f", "h", "ts", "ch", "sh", "sch", "", "y", "", "e", "yu", "ya"};
    var map = new HashMap<Character, String>();
    for (int i = 0; i < cyr.length(); i++) {
      map.put(cyr.charAt(i), lat[i]);
    }
    return map;
  }
}
