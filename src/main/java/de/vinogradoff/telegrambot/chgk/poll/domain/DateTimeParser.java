package de.vinogradoff.telegrambot.chgk.poll.domain;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the date and time anywhere in a command's arguments, in any order and in many spellings
 * (Russian, English, German, with typos). Everything else is returned as free text in its original order.
 *
 * <p>Dates: 31.12, 31.12., 31/12, 31-12, 31.12.26, 31.12.2026, 2026-12-31, "31 декабря", "Dec 31",
 * "31st December", weekdays (пт, пятница, в пятницу, fri, Friday, Freitag, with typos) and
 * сегодня/завтра/послезавтра, today/tomorrow, heute/morgen/übermorgen.
 *
 * <p>Times: 19:30, 19.30, 19ч, 19h30, 19:30ч, "19 Uhr", 7pm, 7:30pm, "7 вечера", "в 19", 19:30-22:00 (start),
 * and a bare hour right next to the date ("пт 19").
 *
 * <p>"12.05" can be a date or a time; it is resolved from context: a time elsewhere makes it the date,
 * a date elsewhere makes it the time, and next to a weekday it is the date only if the weekdays agree.
 */
public final class DateTimeParser {

  public record Parsed(LocalDate date, LocalTime time, List<String> freeText) {
  }

  private enum Kind {DATE, WEEK_DAY, TIME, DATE_OR_TIME, BARE_HOUR}

  /** Tokens [start, end) read as a date and/or time. */
  private record Construct(int start, int end, Kind kind, LocalDate date, LocalTime time) {
  }

  private static final Set<String> PREPOSITIONS = Set.of("в", "во", "на", "к", "с", "at", "on", "um", "am", "ab");

  private static final Pattern TIME_COLON = Pattern.compile("(\\d{1,2}):(\\d{2})(?:h|ч|uhr)?");
  private static final Pattern TIME_DOT = Pattern.compile("(\\d{1,2})\\.(\\d{2})(h|ч|uhr)?");
  private static final Pattern TIME_LETTER = Pattern.compile("(\\d{1,2})(?:h|ч|uhr)(\\d{2})?");
  private static final Pattern TIME_AM_PM = Pattern.compile("(\\d{1,2})(?:[:.](\\d{2}))?(am|pm)");
  private static final Pattern TIME_RANGE = Pattern.compile("(\\d{1,2})[:.](\\d{2})[-–—](\\d{1,2})[:.](\\d{2})");
  private static final Pattern DATE_NUMERIC = Pattern.compile("(\\d{1,2})([./-])(\\d{1,2})(?:\\2(\\d{4}|\\d{2}))?");
  private static final Pattern DATE_ISO = Pattern.compile("(\\d{4})-(\\d{1,2})-(\\d{1,2})");
  private static final Pattern DAY_NUMBER = Pattern.compile("(\\d{1,2})(?:st|nd|rd|th|-?го|-?е)?");
  private static final Pattern YEAR = Pattern.compile("(\\d{4})(?:г|года)?");
  private static final Pattern BARE = Pattern.compile("(\\d{1,2})");

  /** Words after an hour: o'clock (no change), afternoon/evening (+12) and morning/night. */
  private static final List<String> HOUR_WORDS = List.of("ч", "час", "часа", "часов", "h", "uhr");
  private static final List<String> PM_WORDS = List.of("pm", "вечера", "дня");
  private static final List<String> AM_WORDS = List.of("am", "утра", "ночи");

  private static final Map<DayOfWeek, List<String>> WEEKDAY_SHORT = Map.of(
          DayOfWeek.MONDAY, List.of("пн", "mon"),
          DayOfWeek.TUESDAY, List.of("вт", "tue", "tues"),
          DayOfWeek.WEDNESDAY, List.of("ср", "wed"),
          DayOfWeek.THURSDAY, List.of("чт", "thu", "thur", "thurs"),
          DayOfWeek.FRIDAY, List.of("пт", "fri"),
          DayOfWeek.SATURDAY, List.of("сб", "sat"),
          DayOfWeek.SUNDAY, List.of("вс", "sun"));

  private static final Map<DayOfWeek, List<String>> WEEKDAY_WORDS = Map.of(
          DayOfWeek.MONDAY, List.of("понедельник", "monday", "montag"),
          DayOfWeek.TUESDAY, List.of("вторник", "tuesday", "dienstag"),
          DayOfWeek.WEDNESDAY, List.of("среда", "среду", "wednesday", "mittwoch"),
          DayOfWeek.THURSDAY, List.of("четверг", "thursday", "donnerstag"),
          DayOfWeek.FRIDAY, List.of("пятница", "пятницу", "friday", "freitag"),
          DayOfWeek.SATURDAY, List.of("суббота", "субботу", "saturday", "samstag"),
          DayOfWeek.SUNDAY, List.of("воскресенье", "sunday", "sonntag"));

  private static final List<List<String>> RELATIVE_DAYS = List.of(
          List.of("сегодня", "today", "heute"),
          List.of("завтра", "tomorrow", "morgen"),
          List.of("послезавтра", "übermorgen"));

  private static final List<List<String>> MONTHS = List.of(
          List.of("январь", "января", "янв", "january", "jan", "januar"),
          List.of("февраль", "февраля", "фев", "february", "feb", "februar"),
          List.of("март", "марта", "мар", "march", "mar", "märz"),
          List.of("апрель", "апреля", "апр", "april", "apr"),
          List.of("май", "мая", "may", "mai"),
          List.of("июнь", "июня", "июн", "june", "jun", "juni"),
          List.of("июль", "июля", "июл", "july", "jul", "juli"),
          List.of("август", "августа", "авг", "august", "aug"),
          List.of("сентябрь", "сентября", "сен", "сент", "september", "sep", "sept"),
          List.of("октябрь", "октября", "окт", "october", "oct", "oktober", "okt"),
          List.of("ноябрь", "ноября", "ноя", "november", "nov"),
          List.of("декабрь", "декабря", "дек", "december", "dec", "dezember", "dez"));

  private DateTimeParser() {
  }

  public static Parsed parse(List<String> args, LocalDate today) {
    var tokens = args.stream().map(DateTimeParser::clean).toList();
    var constructs = recognize(tokens, today);

    int firstFree = firstUncovered(tokens.size(), constructs);
    Construct date = null;
    // the first weekday (or сегодня/завтра) anywhere, so "12.05 пт" can be checked against it
    Construct weekDay = constructs.stream().filter(c -> c.kind() == Kind.WEEK_DAY).findFirst().orElse(null);
    Construct time = null;
    var used = new ArrayList<Construct>();

    for (int i = 0; i < constructs.size(); i++) {
      var c = constructs.get(i);
      var later = constructs.subList(i + 1, constructs.size());
      switch (c.kind()) {
        case DATE -> {
          // a number like "3.5" deep in the description does not override a weekday given up front
          boolean late = c.start() > firstFree && weekDay != null && weekDay.start() < firstFree;
          if (date == null && !late) date = c;
        }
        case TIME -> {
          if (time == null) time = c;
        }
        case DATE_OR_TIME -> {
          if (date == null && time == null) {
            boolean timeLater = later.stream().anyMatch(o -> o.kind() == Kind.TIME);
            boolean dateLater = later.stream().anyMatch(o -> o.kind() == Kind.DATE);
            boolean weekdayDisagrees = weekDay != null && weekDay.date().getDayOfWeek() != c.date().getDayOfWeek();
            if (dateLater && !timeLater || weekdayDisagrees) {
              time = c;
            } else {
              date = c;
            }
          } else if (date == null) {
            date = c;
          } else if (time == null && c.start() < firstFree) {
            time = c;
          }
        }
        case WEEK_DAY, BARE_HOUR -> {
          // weekday chosen above; a bare hour is decided below, once the date is known
        }
      }
    }

    // a weekday next to an explicit date just repeats it; elsewhere it is left as text
    if (date != null && weekDay != null && !adjacent(weekDay, date)) {
      weekDay = null;
    }
    var dateConstruct = date != null ? date : weekDay;

    if (time == null && dateConstruct != null) {
      for (var c : constructs) {
        if (c.kind() == Kind.BARE_HOUR && adjacent(c, dateConstruct)) {
          time = c;
          break;
        }
      }
    }

    for (var c : new Construct[]{date, weekDay, time}) {
      if (c != null) used.add(c);
    }
    var free = new ArrayList<String>();
    for (int i = 0; i < args.size(); i++) {
      int index = i;
      if (used.stream().noneMatch(c -> index >= c.start() && index < c.end())) {
        free.add(args.get(i));
      }
    }
    return new Parsed(
            dateConstruct == null ? null : dateConstruct.date(),
            time == null ? null : time.time(),
            free);
  }

  private static List<Construct> recognize(List<String> tokens, LocalDate today) {
    var result = new ArrayList<Construct>();
    int i = 0;
    while (i < tokens.size()) {
      var c = recognizeAt(tokens, i, today);
      if (c == null && PREPOSITIONS.contains(tokens.get(i)) && i + 1 < tokens.size()) {
        var next = recognizeAt(tokens, i + 1, today);
        if (next != null) {
          // "в 19" is a time even though a bare number elsewhere is not
          var kind = next.kind() == Kind.BARE_HOUR ? Kind.TIME : next.kind();
          c = new Construct(i, next.end(), kind, next.date(), next.time());
        }
      }
      if (c != null) {
        result.add(c);
        i = c.end();
      } else {
        i++;
      }
    }
    return result;
  }

  private static Construct recognizeAt(List<String> tokens, int i, LocalDate today) {
    var t = tokens.get(i);
    var next = i + 1 < tokens.size() ? tokens.get(i + 1) : "";
    Matcher m;

    // "31 декабря [2027]", "31st December"
    if ((m = DAY_NUMBER.matcher(t)).matches() && month(next) != null) {
      int end = i + 2;
      var year = i + 2 < tokens.size() ? year(tokens.get(i + 2)) : null;
      if (year != null) end++;
      var date = date(today, Integer.parseInt(m.group(1)), month(next), year);
      if (date != null) return new Construct(i, end, Kind.DATE, date, null);
    }
    // "Dec 31", "декабря 31"
    if (month(t) != null && (m = DAY_NUMBER.matcher(next)).matches()) {
      var date = date(today, Integer.parseInt(m.group(1)), month(t), null);
      if (date != null) return new Construct(i, i + 2, Kind.DATE, date, null);
    }
    if ((m = TIME_RANGE.matcher(t)).matches()) {
      var time = time(m.group(1), m.group(2));
      if (time != null) return new Construct(i, i + 1, Kind.TIME, null, time);
    }
    if ((m = TIME_AM_PM.matcher(t)).matches()) {
      var time = amPm(time(m.group(1), m.group(2)), m.group(3));
      if (time != null) return new Construct(i, i + 1, Kind.TIME, null, time);
    }
    if ((m = TIME_COLON.matcher(t)).matches() || (m = TIME_LETTER.matcher(t)).matches()) {
      var time = time(m.group(1), m.group(2));
      if (time != null) return withHourWord(tokens, i, time);
    }
    if ((m = DATE_ISO.matcher(t)).matches()) {
      var date = date(today, Integer.parseInt(m.group(3)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(1)));
      if (date != null) return new Construct(i, i + 1, Kind.DATE, date, null);
    }
    var dotTime = (m = TIME_DOT.matcher(t)).matches() ? time(m.group(1), m.group(2)) : null;
    boolean timeSuffix = dotTime != null && m.group(3) != null;
    LocalDate numericDate = null;
    if ((m = DATE_NUMERIC.matcher(t)).matches()) {
      var year = m.group(4) == null ? null : Integer.parseInt(m.group(4));
      numericDate = date(today, Integer.parseInt(m.group(1)), Integer.parseInt(m.group(3)), year);
    }
    if (dotTime != null && (numericDate == null || timeSuffix || hourWordAt(tokens, i + 1) != null)) {
      return withHourWord(tokens, i, dotTime);
    }
    if (numericDate != null) {
      var kind = dotTime != null ? Kind.DATE_OR_TIME : Kind.DATE;
      return new Construct(i, i + 1, kind, numericDate, dotTime);
    }
    if ((m = BARE.matcher(t)).matches()) {
      var time = time(m.group(1), null);
      if (time != null) {
        var withWord = withHourWord(tokens, i, time);
        return withWord.end() > i + 1 ? withWord : new Construct(i, i + 1, Kind.BARE_HOUR, null, time);
      }
    }
    var weekDay = weekDay(t);
    if (weekDay != null) {
      return new Construct(i, i + 1, Kind.WEEK_DAY, today.with(TemporalAdjusters.next(weekDay)), null);
    }
    var relative = relativeDay(t);
    if (relative != null) {
      return new Construct(i, i + 1, Kind.WEEK_DAY, today.plusDays(relative), null);
    }
    return null;
  }

  /** Extends a time with a following "ч", "Uhr", "pm", "вечера" etc. */
  private static Construct withHourWord(List<String> tokens, int i, LocalTime time) {
    var word = hourWordAt(tokens, i + 1);
    if (word == null) {
      return new Construct(i, i + 1, Kind.TIME, null, time);
    }
    var adjusted = HOUR_WORDS.contains(word) ? time : amPm(time, PM_WORDS.contains(word) ? "pm" : "am");
    return new Construct(i, i + 2, Kind.TIME, null, adjusted);
  }

  private static String hourWordAt(List<String> tokens, int i) {
    if (i >= tokens.size()) return null;
    var t = tokens.get(i);
    for (var words : List.of(HOUR_WORDS, PM_WORDS, AM_WORDS)) {
      for (var w : words) {
        if (t.equals(w) || Fuzzy.matches(t, w, false) && w.length() > 2) return w;
      }
    }
    return null;
  }

  private static LocalTime amPm(LocalTime time, String amPm) {
    if (time == null) return null;
    if (amPm.equals("pm") && time.getHour() < 12) return time.plusHours(12);
    if (amPm.equals("am") && time.getHour() == 12) return time.minusHours(12);
    return time;
  }

  private static LocalTime time(String hour, String minute) {
    int h = Integer.parseInt(hour);
    int min = minute == null ? 0 : Integer.parseInt(minute);
    return h <= 23 && min <= 59 ? LocalTime.of(h, min) : null;
  }

  /** A date without a year that has already passed this year means next year. */
  private static LocalDate date(LocalDate today, int day, int month, Integer year) {
    try {
      if (year != null) {
        return LocalDate.of(year < 100 ? 2000 + year : year, month, day);
      }
      var date = LocalDate.of(today.getYear(), month, day);
      return date.isBefore(today) ? date.plusYears(1) : date;
    } catch (DateTimeException e) {
      return null;
    }
  }

  private static Integer year(String token) {
    var m = YEAR.matcher(token);
    return m.matches() ? Integer.parseInt(m.group(1)) : null;
  }

  private static Integer month(String token) {
    if (Fuzzy.letters(token).isEmpty()) return null;
    for (int i = 0; i < MONTHS.size(); i++) {
      for (var key : MONTHS.get(i)) {
        if (Fuzzy.matches(token, key, false)) return i + 1;
      }
    }
    return null;
  }

  private static DayOfWeek weekDay(String token) {
    for (var e : WEEKDAY_SHORT.entrySet()) {
      if (e.getValue().contains(token)) return e.getKey();
    }
    if (Fuzzy.letters(token).length() < 5) return null;
    for (var e : WEEKDAY_WORDS.entrySet()) {
      for (var key : e.getValue()) {
        if (Fuzzy.matches(token, key, false)) return e.getKey();
      }
    }
    return null;
  }

  private static Integer relativeDay(String token) {
    if (Fuzzy.letters(token).length() < 4) return null;
    // longest first, so "послезавтра" is not read as "завтра"
    for (int days = RELATIVE_DAYS.size() - 1; days >= 0; days--) {
      for (var key : RELATIVE_DAYS.get(days)) {
        if (Fuzzy.matches(token, key, false)) return days;
      }
    }
    return null;
  }

  private static boolean adjacent(Construct a, Construct b) {
    return a.end() == b.start() || b.end() == a.start();
  }

  private static int firstUncovered(int size, List<Construct> constructs) {
    for (int i = 0; i < size; i++) {
      int index = i;
      boolean covered = constructs.stream()
              .anyMatch(c -> c.kind() != Kind.BARE_HOUR && index >= c.start() && index < c.end());
      if (!covered) return i;
    }
    return size;
  }

  private static String clean(String token) {
    return token.toLowerCase(Locale.ROOT)
            .replaceAll("^[\"'«„(\\[]+", "")
            .replaceAll("[\"'»“)\\],;:!?.]+$", "");
  }
}
