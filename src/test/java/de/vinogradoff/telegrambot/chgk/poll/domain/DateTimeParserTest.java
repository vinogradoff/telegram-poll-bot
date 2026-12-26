package de.vinogradoff.telegrambot.chgk.poll.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DateTimeParserTest {

  /** A Saturday: next Friday is 2027-01-01. */
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);

  private static DateTimeParser.Parsed parse(String args) {
    return DateTimeParser.parse(Arrays.asList(args.split(" ")), TODAY);
  }

  @ParameterizedTest(name = "{0}")
  @CsvSource(delimiter = '|', value = {
          // weekday + time, any order, any spelling
          "пт 19:30                     | 2027-01-01 | 19:30",
          "19:30 пт                     | 2027-01-01 | 19:30",
          "пятница 19.30                | 2027-01-01 | 19:30",
          "в пятницу в 19:30            | 2027-01-01 | 19:30",
          "пятнциа 19:30                | 2027-01-01 | 19:30",
          "Пятницу 19ч                  | 2027-01-01 | 19:00",
          "ПТ, 19:30                    | 2027-01-01 | 19:30",
          "friday 7pm                   | 2027-01-01 | 19:00",
          "Fri 7:30pm                   | 2027-01-01 | 19:30",
          "Freitag 19 Uhr               | 2027-01-01 | 19:00",
          "пт 19                        | 2027-01-01 | 19:00",
          "19 пт                        | 2027-01-01 | 19:00",
          "пт в 19                      | 2027-01-01 | 19:00",
          "пт в 7 вечера                | 2027-01-01 | 19:00",
          "в среду 19h30                | 2026-12-30 | 19:30",
          "четверг 19:30ч               | 2026-12-31 | 19:30",
          "понеделник 19:30             | 2026-12-28 | 19:30",
          "пт 19:30-22:00               | 2027-01-01 | 19:30",
          // numeric dates, any order
          "31.12 19:30                  | 2026-12-31 | 19:30",
          "19:30 31.12                  | 2026-12-31 | 19:30",
          "31.12. 19:30                 | 2026-12-31 | 19:30",
          "31/12 19:30                  | 2026-12-31 | 19:30",
          "31-12 19:30                  | 2026-12-31 | 19:30",
          "31.12.2026 19:30             | 2026-12-31 | 19:30",
          "15.1.27 19:30                | 2027-01-15 | 19:30",
          "2027-01-15 19:30             | 2027-01-15 | 19:30",
          "1.3 19:30                    | 2027-03-01 | 19:30",
          "4.12 19:30                   | 2027-12-04 | 19:30",
          // month names
          "31 декабря 19:30             | 2026-12-31 | 19:30",
          "19:30 31 дек                 | 2026-12-31 | 19:30",
          "31 декабрья в 19:30          | 2026-12-31 | 19:30",
          "15 января 2027 19:30         | 2027-01-15 | 19:30",
          "Dec 31 7pm                   | 2026-12-31 | 19:00",
          "31st December 19:30          | 2026-12-31 | 19:30",
          "31 Dezember 19 Uhr           | 2026-12-31 | 19:00",
          "1 мая 19:30                  | 2027-05-01 | 19:30",
          // relative days
          "завтра 19:30                 | 2026-12-27 | 19:30",
          "сегодня в 7 вечера           | 2026-12-26 | 19:00",
          "послезавтра 19:30            | 2026-12-28 | 19:30",
          "tomorrow 19:30               | 2026-12-27 | 19:30",
          // 12.05 is a date or a time, decided by context
          "12.05 19:30                  | 2027-05-12 | 19:30",
          "19:30 12.05                  | 2027-05-12 | 19:30",
          "31.12 12.05                  | 2026-12-31 | 12:05",
          "пт 12.05                     | 2027-01-01 | 12:05",
          "пятница 31.12 19:30          | 2026-12-31 | 19:30",
  })
  void shouldFindDateAndTime(String args, LocalDate date, LocalTime time) {
    var parsed = parse(args);
    assertThat(parsed.date()).isEqualTo(date);
    assertThat(parsed.time()).isEqualTo(time);
  }

  @Test
  void shouldKeepTheRestAsTextInOrder() {
    var parsed = parse("4.12 19:30 APROPO Турнир сложности 3.5");
    assertThat(parsed.date()).isEqualTo(LocalDate.of(2027, 12, 4));
    assertThat(parsed.freeText()).containsExactly("APROPO", "Турнир", "сложности", "3.5");
  }

  @Test
  void shouldKeepTextBetweenDateAndTime() {
    var parsed = parse("пт Тема 17:00 адрес");
    assertThat(parsed.freeText()).containsExactly("Тема", "адрес");
    assertThat(parsed.time()).isEqualTo(LocalTime.of(17, 0));
  }

  @Test
  void shouldNotTakeNumbersFromTheDescriptionAsTime() {
    var parsed = parse("пт China Star Турнир 3.5 тур 2");
    assertThat(parsed.date()).isEqualTo(LocalDate.of(2027, 1, 1));
    assertThat(parsed.time()).isNull();
    assertThat(parsed.freeText()).containsExactly("China", "Star", "Турнир", "3.5", "тур", "2");
  }

  @Test
  void shouldLeaveWeekdayInTextWhenAnExplicitDateIsElsewhere() {
    var parsed = parse("31.12 19:30 China встречаемся в пятницу");
    assertThat(parsed.date()).isEqualTo(LocalDate.of(2026, 12, 31));
    assertThat(parsed.freeText()).containsExactly("China", "встречаемся", "в", "пятницу");
  }

  @Test
  void shouldTreatAWordAfterTheDateAsPlaceNotTime() {
    // crashed the old positional parser, which read "брауарте" as the time
    var event = Event.of(parse("29.12 брауарте"), false, "", "19:00", "Clubhaus", "");
    assertThat(event.startTime()).isEqualTo(LocalDate.of(2026, 12, 29).atTime(19, 0));
    assertThat(event.place()).isEqualTo("брауарте");
    assertThat(KnownPlace.find(event.place())).contains(KnownPlace.BRAUART_DUESSELDORF);
  }

  @Test
  void shouldKeepQuotedPlace() {
    var parsed = DateTimeParser.parse(List.of("пт", "19:00", "Brau Art", "Quiz"), TODAY);
    assertThat(parsed.freeText()).containsExactly("Brau Art", "Quiz");
  }

  @ParameterizedTest
  @ValueSource(strings = {"China Star", "Турнир сложности", "среди друзей", "в клубе", "Sonne", "Завтрак у Тиффани",
          "31.02", "32.12", "Moonlight"})
  void shouldNotFindADate(String args) {
    assertThat(parse(args).date()).isNull();
  }

  @Test
  void shouldMissTimeWhenNotGiven() {
    var parsed = parse("в пятницу China");
    assertThat(parsed.date()).isEqualTo(LocalDate.of(2027, 1, 1));
    assertThat(parsed.time()).isNull();
    assertThat(parsed.freeText()).containsExactly("China");
  }
}
