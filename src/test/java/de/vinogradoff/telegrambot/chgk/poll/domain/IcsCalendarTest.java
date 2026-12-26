package de.vinogradoff.telegrambot.chgk.poll.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class IcsCalendarTest {

  private static final Instant NOW = Instant.parse("2026-12-26T10:00:00Z");

  @Test
  void shouldConvertBerlinTimeToUtcWithDefaultDuration() {
    // winter: Berlin is UTC+1
    var event = new Event(LocalDateTime.of(2026, 12, 31, 19, 15), "четверг", "", "China Star", "");

    var ics = IcsCalendar.toIcs(event, "ЧГК", IcsCalendar.DEFAULT_DURATION, NOW);

    assertThat(ics)
            .startsWith("BEGIN:VCALENDAR\r\n")
            .endsWith("END:VCALENDAR\r\n")
            .contains("\r\nDTSTART:20261231T181500Z\r\n")
            .contains("\r\nDTEND:20261231T211500Z\r\n")
            .contains("\r\nDTSTAMP:20261226T100000Z\r\n")
            .contains("\r\nSUMMARY:ЧГК\r\n")
            .contains("\r\nLOCATION:China Star\r\n")
            .doesNotContain("DESCRIPTION");
  }

  @Test
  void shouldUseSummerTime() {
    // summer: Berlin is UTC+2
    var event = new Event(LocalDateTime.of(2027, 7, 1, 19, 0), "четверг", "", "", "");

    var ics = IcsCalendar.toIcs(event, "x", IcsCalendar.DEFAULT_DURATION, NOW);

    assertThat(ics).contains("DTSTART:20270701T170000Z").contains("DTEND:20270701T200000Z")
            .doesNotContain("LOCATION");
  }

  @Test
  void shouldEscapeText() {
    assertThat(IcsCalendar.escape("a,b;c\\d\ne")).isEqualTo("a\\,b\\;c\\\\d\\ne");
  }

  @Test
  void shouldFoldLongLinesWithoutBreakingUtf8() {
    var longText = "Рассказывает Александр Кимков. В помещении до 12 мест. Вход 10 евро.";
    var event = new Event(LocalDateTime.of(2026, 12, 31, 17, 0), "четверг", "", "Frixheimer Str. 9, 50767 Köln", longText);

    var ics = IcsCalendar.toIcs(event, "Беседа на тему чего-то очень интересного и длинного", IcsCalendar.DEFAULT_DURATION, NOW);

    for (var line : ics.split("\r\n")) {
      assertThat(line.getBytes(StandardCharsets.UTF_8).length).as(line).isLessThanOrEqualTo(75);
    }
    var unfolded = ics.replace("\r\n ", "");
    assertThat(unfolded).contains("DESCRIPTION:" + longText.replace(",", "\\,"))
            .contains("LOCATION:Frixheimer Str. 9\\, 50767 Köln");
  }

  @ParameterizedTest
  @ValueSource(strings = {"online", "Online", "ONLINE", "on-line", "onlain", "Online-турнир",
          "онлайн", "Онлайн", "ОНЛАЙН", "он-лайн", "онлаин", "играем онлайне", "через Zoom, онлайн"})
  void shouldDetectOnline(String text) {
    assertThat(IcsCalendar.mentionsOnline(text)).isTrue();
  }

  @ParameterizedTest
  @ValueSource(strings = {"China Star", "Clubhaus DSC 99 e.V.", "Frixheimer Str. 9, 50767 Köln",
          "Турнир сложности 3.5", "line", "лайн", "Moonlight bar", ""})
  void shouldNotDetectOnline(String text) {
    assertThat(IcsCalendar.mentionsOnline(text)).isFalse();
  }

  @Test
  void shouldUseOnlineLocationAndShorterDurationWhenPlaceIsOnline() {
    var event = new Event(LocalDateTime.of(2026, 12, 31, 19, 15), "четверг", "", "Онлайн через Zoom", "");

    var ics = new String(IcsCalendar.toIcsBytes(event, "ЧГК"), StandardCharsets.UTF_8);

    assertThat(ics).contains("\r\nLOCATION:online\r\n")
            .contains("DTSTART:20261231T181500Z")
            .contains("DTEND:20261231T194500Z");
  }

  @Test
  void shouldDetectOnlineInDescription() {
    var event = new Event(LocalDateTime.of(2026, 12, 31, 19, 15), "четверг", "", "China Star", "играем online");

    var ics = new String(IcsCalendar.toIcsBytes(event, "ЧГК"), StandardCharsets.UTF_8);

    assertThat(ics).contains("\r\nLOCATION:online\r\n")
            .doesNotContain("China Star")
            .contains("DTEND:20261231T194500Z")
            .contains("DESCRIPTION:играем online");
  }

  @Test
  void shouldKeepPlaceAndTwoHoursWhenNotOnline() {
    var event = new Event(LocalDateTime.of(2026, 12, 31, 19, 15), "четверг", "", "China Star", "");

    var ics = new String(IcsCalendar.toIcsBytes(event, "ЧГК"), StandardCharsets.UTF_8);

    assertThat(ics).contains("LOCATION:China Star").contains("DTEND:20261231T211500Z");
  }

  @Test
  void shouldNameFileByDate() {
    var event = new Event(LocalDateTime.of(2026, 1, 5, 19, 0), "понедельник", "", "", "");
    assertThat(IcsCalendar.fileName(event)).isEqualTo("event-2026-01-05.ics");
  }
}
