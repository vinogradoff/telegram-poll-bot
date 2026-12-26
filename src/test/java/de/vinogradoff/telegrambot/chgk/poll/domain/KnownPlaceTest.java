package de.vinogradoff.telegrambot.chgk.poll.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class KnownPlaceTest {

  @ParameterizedTest
  @ValueSource(strings = {"Ottoman", "ottoman", "OTTOMAN", "Otoman", "Ottomann", "Ottaman", "Ottomon", "Otttoman",
          "Ottman", "Restaurant Ottoman", "Ottoman Düsseldorf", "Оттоман", "оттоман", "Отоман", "Оттаман",
          "в Оттомане", "с Оттоманом", "ресторан \"Оттоман\""})
  void shouldRecogniseOttoman(String place) {
    assertThat(KnownPlace.find(place)).contains(KnownPlace.OTTOMAN_DUESSELDORF);
  }

  @ParameterizedTest
  @ValueSource(strings = {"China Star", "Clubhaus DSC 99 e.V.", "Osman", "Atman", "Ottomanenreich", "Lu Fung",
          "Frixheimer Str. 9, 50767 Köln", "Атаман", "Осман", ""})
  void shouldNotRecogniseOtherPlaces(String place) {
    assertThat(KnownPlace.find(place)).isEmpty();
  }

  @ParameterizedTest
  @ValueSource(strings = {"BrauArt", "brauart", "BRAUART", "Brau Art", "Brau-Art", "Bräuart", "Brauard", "Braurt",
          "Brauartt", "BrauArt am Volksgarten", "Britische Biere", "britische biere", "Britishe Biere",
          "British Beer", "БрауАрт", "Брауарт", "Брау Арт", "в БрауАрте"})
  void shouldRecogniseBrauArt(String place) {
    assertThat(KnownPlace.find(place)).contains(KnownPlace.BRAUART_DUESSELDORF);
  }

  @ParameterizedTest
  @ValueSource(strings = {"Brauerei", "Brauhaus", "Uerige", "Art Bar", "Britische Küche", "Брауэрей"})
  void shouldNotRecogniseBrauArtLookalikes(String place) {
    assertThat(KnownPlace.find(place)).isEmpty();
  }

  @Test
  void shouldPutBrauArtAddressAndPointIntoIcs() {
    var event = new Event(LocalDateTime.of(2026, 12, 31, 19, 15), "четверг", "", "Brau Art", "");

    var ics = new String(IcsCalendar.toIcsBytes(event, "ЧГК"), StandardCharsets.UTF_8).replace("\r\n ", "");

    assertThat(ics)
            .contains("\r\nLOCATION:BrauArt – Britische Biere\\nEmmastraße 25\\, 40227 Düsseldorf\\, Germany\r\n")
            .contains("\r\nGEO:51.2094608;6.7992148\r\n")
            .contains(":geo:51.2094608,6.7992148\r\n");
  }

  @Test
  void shouldPutExactAddressAndPointIntoIcs() {
    var event = new Event(LocalDateTime.of(2026, 12, 31, 19, 15), "четверг", "", "Оттоман", "");

    var ics = new String(IcsCalendar.toIcsBytes(event, "ЧГК"), StandardCharsets.UTF_8).replace("\r\n ", "");

    assertThat(ics)
            .contains("\r\nLOCATION:Restaurant Ottoman\\nGraf-Adolf-Straße 88\\, 40210 Düsseldorf\\, Germany\r\n")
            .contains("\r\nGEO:51.2195585;6.7885002\r\n")
            .contains("X-APPLE-STRUCTURED-LOCATION;VALUE=URI;X-ADDRESS=\"Graf-Adolf-Straße 88, 40210 Düsseldorf, Germany\"")
            .contains(":geo:51.2195585,6.7885002\r\n")
            .contains("DTEND:20261231T211500Z");
  }

  @Test
  void shouldPreferOnline() {
    var event = new Event(LocalDateTime.of(2026, 12, 31, 19, 15), "четверг", "", "Ottoman", "онлайн трансляция");

    var ics = new String(IcsCalendar.toIcsBytes(event, "ЧГК"), StandardCharsets.UTF_8);

    assertThat(ics).contains("LOCATION:online").doesNotContain("GEO:");
  }
}
