package de.vinogradoff.telegrambot.chgk.poll.domain;

import org.apache.tools.ant.types.Commandline;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public record Event(LocalDateTime startTime, String dayOfWeek, String topic, String place, String otherInformation) {

  /** A leading "в"/"at" before the place is dropped: "/chgk пт 19:00 в China Star". */
  private static final Set<String> PLACE_PREPOSITIONS = Set.of("в", "во", "at", "in", "im", "bei");

  /**
   * Builds the event from parsed arguments. The date and time may be anywhere in the arguments (see
   * {@link DateTimeParser}); the remaining words, in order, are: [topic] place other information...
   *
   * @param withTopic       whether the first remaining word is the topic
   * @param defaultTime     used when no time was given, as H:mm
   * @throws IllegalArgumentException if no date was found
   */
  public static Event of(DateTimeParser.Parsed parsed, boolean withTopic, String defaultTopic, String defaultTime,
                         String defaultPlace, String defaultOtherInformation) {
    if (parsed.date() == null) {
      throw new IllegalArgumentException("No date found");
    }
    var time = parsed.time() != null ? parsed.time() : LocalTime.parse(defaultTime, DateTimeFormatter.ofPattern("H:mm"));
    var free = new ArrayList<>(parsed.freeText());

    var topic = withTopic && !free.isEmpty() ? free.remove(0) : defaultTopic;
    if (free.size() > 1 && PLACE_PREPOSITIONS.contains(free.get(0).toLowerCase(Locale.ROOT))) {
      free.remove(0);
    }
    var place = free.isEmpty() ? defaultPlace : free.remove(0);
    var otherInformation = free.isEmpty() ? defaultOtherInformation : String.join(" ", free);

    var start = parsed.date().atTime(time);
    var day = DateTimeFormatter.ofPattern("EEEE", Locale.forLanguageTag("ru")).format(start);
    return new Event(start, day, topic, place, otherInformation);
  }

  /** Parses a whole command line such as "/cmd date topic time place info" (with topic). */
  public static Event fromCmdArgs(String cmd, String defaultTopic, String defaultTime, String defaultPlace,
                                  String defaultOtherInformation) {
    var args = Arrays.asList(Commandline.translateCommandline(cmd));
    var parsed = DateTimeParser.parse(args.subList(1, args.size()), LocalDate.now(IcsCalendar.EVENT_ZONE));
    return of(parsed, true, defaultTopic, defaultTime, defaultPlace, defaultOtherInformation);
  }
}
