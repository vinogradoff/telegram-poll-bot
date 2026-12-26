package de.vinogradoff.telegrambot.chgk.poll.domain;

import java.util.*;

/**
 * A venue with an exact address and map point, recognised in the user's free-text place even with
 * typos or written in Cyrillic.
 */
public record KnownPlace(String name, String address, double latitude, double longitude, List<String> keys) {

  /** Restaurant Ottoman, Düsseldorf (address and point from OpenStreetMap). */
  public static final KnownPlace OTTOMAN_DUESSELDORF = new KnownPlace(
          "Restaurant Ottoman",
          "Graf-Adolf-Straße 88, 40210 Düsseldorf, Germany",
          51.2195585, 6.7885002,
          List.of("ottoman"));

  /** BrauArt (Britische Biere), Emmastraße, Düsseldorf (address and point from OpenStreetMap). */
  public static final KnownPlace BRAUART_DUESSELDORF = new KnownPlace(
          "BrauArt – Britische Biere",
          "Emmastraße 25, 40227 Düsseldorf, Germany",
          51.2094608, 6.7992148,
          List.of("brauart", "britische biere", "british beer"));

  private static final List<KnownPlace> ALL = List.of(OTTOMAN_DUESSELDORF, BRAUART_DUESSELDORF);

  private static final Map<Character, String> CYRILLIC_TO_LATIN = cyrillicToLatin();

  /** Returns the known place mentioned in the text, if any. */
  public static Optional<KnownPlace> find(String text) {
    if (text == null || text.isBlank()) {
      return Optional.empty();
    }
    var words = Arrays.stream(normalize(text).split("[^a-z]+")).filter(w -> !w.isEmpty()).toList();
    // single words plus adjacent pairs, so "Brau Art" and "Britische Biere" match like one word
    var candidates = new ArrayList<>(words);
    for (int i = 0; i + 1 < words.size(); i++) {
      candidates.add(words.get(i) + words.get(i + 1));
    }
    for (var place : ALL) {
      for (var candidate : candidates) {
        if (place.matches(candidate)) {
          return Optional.of(place);
        }
      }
    }
    return Optional.empty();
  }

  /**
   * A word matches when it is within one edit of the key, or starts with such a prefix
   * (so Russian case endings like "оттомане", "оттоманом" also match).
   */
  boolean matches(String word) {
    for (var key : keys) {
      if (matchesKey(word, normalize(key).replaceAll("[^a-z]", ""))) {
        return true;
      }
    }
    return false;
  }

  private static boolean matchesKey(String word, String key) {
    if (word.length() < key.length() - 1) {
      return false;
    }
    for (int len = key.length() - 1; len <= Math.min(word.length(), key.length() + 1); len++) {
      if (levenshtein(word.substring(0, len), key) <= 1) {
        // a longer word may only add a short ending, not be a different word that starts similarly
        if (word.length() - len <= 2) {
          return true;
        }
      }
    }
    return false;
  }

  /**
   * Lowercases, folds umlauts, transliterates Cyrillic to Latin and collapses doubled letters
   * ("Оттоман" -> "otoman", "Bräuart" -> "brauart").
   */
  static String normalize(String text) {
    var sb = new StringBuilder();
    var folded = text.toLowerCase(Locale.ROOT)
            .replace("ä", "a").replace("ö", "o").replace("ü", "u").replace("ß", "ss");
    for (char c : folded.toCharArray()) {
      sb.append(CYRILLIC_TO_LATIN.getOrDefault(c, String.valueOf(c)));
    }
    return sb.toString().replaceAll("([a-z])\\1+", "$1");
  }

  private static int levenshtein(String a, String b) {
    var prev = new int[b.length() + 1];
    var curr = new int[b.length() + 1];
    for (int j = 0; j <= b.length(); j++) {
      prev[j] = j;
    }
    for (int i = 1; i <= a.length(); i++) {
      curr[0] = i;
      for (int j = 1; j <= b.length(); j++) {
        int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
        curr[j] = Math.min(Math.min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost);
      }
      var tmp = prev;
      prev = curr;
      curr = tmp;
    }
    return prev[b.length()];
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
