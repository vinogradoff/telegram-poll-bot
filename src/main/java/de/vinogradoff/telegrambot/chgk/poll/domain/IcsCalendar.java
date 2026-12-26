package de.vinogradoff.telegrambot.chgk.poll.domain;

import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Builds an iCalendar (RFC 5545) file for an event, so it can be added to any calendar app.
 */
public final class IcsCalendar {

  public static final Duration DEFAULT_DURATION = Duration.ofHours(2);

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
    if (!isBlank(event.place())) {
      line(sb, "LOCATION:" + escape(event.place().trim()));
    }
    if (!isBlank(event.otherInformation())) {
      line(sb, "DESCRIPTION:" + escape(event.otherInformation().trim()));
    }
    line(sb, "END:VEVENT");
    line(sb, "END:VCALENDAR");
    return sb.toString();
  }

  public static byte[] toIcsBytes(Event event, String title) {
    return toIcs(event, title, DEFAULT_DURATION, Instant.now()).getBytes(StandardCharsets.UTF_8);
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
