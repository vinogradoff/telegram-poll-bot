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

  /** Returns the known place mentioned in the text, if any. */
  public static Optional<KnownPlace> find(String text) {
    if (text == null || text.isBlank()) {
      return Optional.empty();
    }
    var words = Arrays.stream(Fuzzy.normalize(text).split("[^a-z]+")).filter(w -> !w.isEmpty()).toList();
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

  /** A word matches a key with one typo and an optional short ending (Russian cases). */
  boolean matches(String word) {
    return keys.stream().anyMatch(key -> Fuzzy.matches(word, key, true));
  }
}
