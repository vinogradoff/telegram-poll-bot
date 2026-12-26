package de.vinogradoff.telegrambot.chgk.poll.domain;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Builds an iCalendar (RFC 5545) file for an event, so it can be added to any calendar app.
 */
public final class IcsCalendar {

  public static final Duration DEFAULT_DURATION = Duration.ofHours(3);
  public static final Duration ONLINE_DURATION = Duration.ofMinutes(90);
  public static final String ONLINE_LOCATION = "online";

  /**
   * Matches "online" in Russian or English, tolerant to case, a hyphen and common misspellings:
   * online, on-line, onlain, Online-турнир, онлайн, он-лайн, онлаин, онлайне, ОНЛАЙН.
   */
  private static final Pattern ONLINE = Pattern.compile("(on|он)-?(line|lain|лайн|лаин)",
          Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);

  /** Event times are entered by users as Berlin local time. */
  public static final ZoneId EVENT_ZONE = ZoneId.of("Europe/Berlin");

  private static final DateTimeFormatter UTC_FORMAT =
          DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);
  private static final int MAX_LINE_OCTETS = 75;

  private IcsCalendar() {
  }

  public static String toIcs(Event event, String title, Duration duration, Instant now) {
    var start = event.startTime().atZone(EVENT_ZONE).toInstant();
    var end = start.plus(duration);
    var sb = new StringBuilder();
    line(sb, "BEGIN:VCALENDAR");
    line(sb, "VERSION:2.0");
    line(sb, "PRODID:-//vinogradoff//telegram-poll-bot//RU");
    line(sb, "CALSCALE:GREGORIAN");
    line(sb, "METHOD:PUBLISH");
    line(sb, "BEGIN:VEVENT");
    line(sb, "UID:" + UUID.randomUUID() + "@telegram-poll-bot");
    line(sb, "DTSTAMP:" + UTC_FORMAT.format(now));
    line(sb, "DTSTART:" + UTC_FORMAT.format(start));
    line(sb, "DTEND:" + UTC_FORMAT.format(end));
    line(sb, "SUMMARY:" + escape(title));
    var knownPlace = KnownPlace.find(event.place());
    if (isOnline(event)) {
      line(sb, "LOCATION:" + ONLINE_LOCATION);
    } else if (knownPlace.isPresent()) {
      appendKnownPlace(sb, knownPlace.get());
    } else if (!isBlank(event.place())) {
      line(sb, "LOCATION:" + escape(event.place().trim()));
    }
    if (!isBlank(event.otherInformation())) {
      line(sb, "DESCRIPTION:" + escape(event.otherInformation().trim()));
    }
    line(sb, "END:VEVENT");
    line(sb, "END:VCALENDAR");
    return sb.toString();
  }

  /**
   * Full address as LOCATION, the point as GEO, and Apple's structured location so iOS/macOS
   * Calendar shows a map pin and travel time.
   */
  private static void appendKnownPlace(StringBuilder sb, KnownPlace place) {
    var lat = String.format(Locale.ROOT, "%.7f", place.latitude());
    var lon = String.format(Locale.ROOT, "%.7f", place.longitude());
    line(sb, "LOCATION:" + escape(place.name() + "\n" + place.address()));
    line(sb, "GEO:" + lat + ";" + lon);
    line(sb, "X-APPLE-STRUCTURED-LOCATION;VALUE=URI;X-ADDRESS=\"" + place.address()
            + "\";X-APPLE-RADIUS=70;X-TITLE=\"" + place.name() + "\":geo:" + lat + "," + lon);
  }

  public static byte[] toIcsBytes(Event event, String title) {
    var duration = isOnline(event) ? ONLINE_DURATION : DEFAULT_DURATION;
    return toIcs(event, title, duration, Instant.now()).getBytes(StandardCharsets.UTF_8);
  }

  /** True if the place or the description mentions online, in Russian or English. */
  public static boolean isOnline(Event event) {
    return mentionsOnline(event.place()) || mentionsOnline(event.otherInformation());
  }

  static boolean mentionsOnline(String text) {
    return text != null && ONLINE.matcher(text).find();
  }

  public static String fileName(Event event) {
    return "event-" + event.startTime().format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) + ".ics";
  }

  private static boolean isBlank(String s) {
    return s == null || s.isBlank();
  }

  static String escape(String text) {
    return text.replace("\\", "\\\\")
            .replace(";", "\\;")
            .replace(",", "\\,")
            .replace("\r\n", "\\n")
            .replace("\n", "\\n");
  }

  /** Appends a content line, folded at 75 octets without splitting UTF-8 characters, ending in CRLF. */
  private static void line(StringBuilder sb, String content) {
    int octets = 0;
    for (int i = 0; i < content.length(); ) {
      int cp = content.codePointAt(i);
      int len = new String(Character.toChars(cp)).getBytes(StandardCharsets.UTF_8).length;
      if (octets + len > MAX_LINE_OCTETS) {
        sb.append("\r\n ");
        octets = 1; // the leading space of the continuation line
      }
      sb.appendCodePoint(cp);
      octets += len;
      i += Character.charCount(cp);
    }
    sb.append("\r\n");
  }
}
