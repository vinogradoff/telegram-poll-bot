package de.vinogradoff.telegrambot.chgk.poll;

import de.vinogradoff.telegrambot.chgk.poll.domain.*;
import org.apache.tools.ant.types.Commandline;
import org.telegram.telegrambots.bots.TelegramLongPollingBot;
import org.telegram.telegrambots.meta.api.methods.pinnedmessages.PinChatMessage;
import org.telegram.telegrambots.meta.api.methods.polls.SendPoll;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.Update;
import org.telegram.telegrambots.meta.api.methods.send.SendDocument;
import org.telegram.telegrambots.meta.api.objects.InputFile;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.*;

import static java.time.format.DateTimeFormatter.ofPattern;

public class CustomPollBot extends TelegramLongPollingBot {

  public CustomPollBot(String token) {
    super(token);
  }


  @Override
  public void onUpdateReceived(Update update) {
    // We check if the update has a message and the message has text
    try {
      if (update.hasMessage() && update.getMessage().hasText()) {
        var cmd = update.getMessage().getText();
        var command = cmd.toLowerCase(Locale.ROOT);

        var chatId = update.getMessage().getChatId().toString();
        EventPoll eventPoll = null;
        SendMessage message = null;

        var params = new ArrayList<>(Arrays.asList(Commandline.translateCommandline(cmd)));
        var args = params.subList(1, params.size());
        var parsed = DateTimeParser.parse(args, LocalDate.now(IcsCalendar.EVENT_ZONE));
        var dateHint = """
                Не понял дату. Дата и время — в любом порядке и почти в любом виде, например:
                /chgk пт 19:30
                /chgk 19:30 31.12
                /chgk в пятницу в 7 вечера
                /chgk 31 декабря 19ч China Star""";
        var standardOptions = List.of("Буду", "Не буду", "Не знаю ещё");

        if (cmd.startsWith("/") && params.size() == 1) {
          message = textMessage(chatId, """
                      Формат: /chgk или /quiz <дата> [время] [место] [другая информация]
                      Дата и время — в любом порядке: 31.12, 31/12, 31 декабря, пт, пятница, завтра; 19:30, 19.30, 19ч, 7 вечера
                      Примеры: /chgk 4.12 19:30 APROPO Турнир сложности 3.5
                               /chgk 19:30 ср APROPO Турнир сложности 3.5
                               /chgk в четверг в 7 вечера APROPO
                  """);
        } else if (command.startsWith("/chgk") || command.startsWith("чгк")) {
          if (parsed.date() == null) {
            message = textMessage(chatId, dateHint);
          } else {
            eventPoll = createPoll(chatId, Event.of(parsed, false, "", "19:15", "China Star", ""),
                    "ЧГК %s, начало в %s в %s", standardOptions);
          }
        } else if (command.startsWith("/quiz") || command.startsWith("квиз")) {
          if (parsed.date() == null) {
            message = textMessage(chatId, dateHint.replace("/chgk", "/quiz"));
          } else {
            eventPoll = createPoll(chatId, Event.of(parsed, false, "", "19:00", "Clubhaus DSC 99 e.V.", ""),
                    "Квиз %s, начало в %s в %s", standardOptions);
          }
        } else if (command.startsWith("/poll") || command.startsWith("опрос")) {
          if (parsed.date() == null || parsed.time() == null) {
            message = textMessage(chatId, "Укажите дату и время. Пример: /poll пт 19:00 Боулинг с друзьями");
          } else {
            var event = Event.of(parsed, false, "", "", "", "");
            var hasPlace = !event.place().isEmpty();
            eventPoll = createPoll(chatId, event,
                    hasPlace ? "%s, начало в %s в %s" : "%s, начало в %s%s", standardOptions);
          }
        } else if (command.startsWith("кимков")) {
          if (parsed.date() == null) {
            message = textMessage(chatId, dateHint.replace("/chgk", "кимков"));
          } else {
            eventPoll = createPoll(chatId, Event.of(parsed, true, "", "17:00", "Frixheimer Str. 9, 50767 Köln",
                            ". Рассказывает Александр Кимков. В помещении до 12 мест. Вход 10 евро. "),
                    "Беседа на тему %s, %s в %s по адресу %s",
                    List.of("Буду",
                            "Буду с +1",
                            "Буду с +2",
                            "Не знаю ещё",
                            "Не буду",
                            "Посмотреть ответы"
                    ));
          }
        }

        if (eventPoll != null) {
          var pollMessage = execute(eventPoll.poll());
          pinWithNotification(chatId, pollMessage.getMessageId());
          sendCalendarFile(chatId, pollMessage.getMessageId(), eventPoll);
        }
        if (message != null) {
          execute(message);
        }

      }
    } catch (TelegramApiException e) {
      e.printStackTrace();
    }


  }

  @Override
  public String getBotUsername() {
    return "vino_chgk_poll_bot";
  }

  private static SendMessage textMessage(String chatId, String text) {
    var message = new SendMessage();
    message.setChatId(chatId);
    message.setText(text);
    return message;
  }

  private EventPoll createPoll(String chatId, Event event, String questionFormat, List<String> options) {
    var question = formatQuestion(questionFormat, event);
    var poll = new SendPoll();
    poll.setChatId(chatId);
    poll.setQuestion(question);
    poll.setOptions(options);
    poll.setIsAnonymous(false);
    return new EventPoll(event, poll);
  }

  /**
   * Pins the poll and notifies all members. Needs the bot to be a group admin with the
   * "pin messages" right; without it the error is logged and the poll stays unpinned.
   */
  private void pinWithNotification(String chatId, Integer messageId) {
    var pin = new PinChatMessage(chatId, messageId);
    pin.setDisableNotification(false);
    try {
      execute(pin);
    } catch (TelegramApiException e) {
      e.printStackTrace();
    }
  }

  /** Posts the event as an .ics file in reply to its poll, without a notification. */
  private void sendCalendarFile(String chatId, Integer pollMessageId, EventPoll eventPoll) {
    var event = eventPoll.event();
    var ics = IcsCalendar.toIcsBytes(event, eventPoll.poll().getQuestion());
    var document = new SendDocument();
    document.setChatId(chatId);
    document.setDocument(new InputFile(new ByteArrayInputStream(ics), IcsCalendar.fileName(event)));
    document.setCaption("📅 Добавить в календарь");
    document.setReplyToMessageId(pollMessageId);
    document.setDisableNotification(true);
    try {
      execute(document);
    } catch (TelegramApiException e) {
      // the poll is already posted; a missing calendar file must not break it
      e.printStackTrace();
    }
  }

  private List<String> enrichCommand(List<String> params, String defaultTopic, String defaultTime, String defaultPlace) {
    var ret = new ArrayList<>(params);
    var numberOfParameters = params.size();
    switch (numberOfParameters) {
      case 3:
        ret.add(defaultPlace);
        break;
      case 2:
        ret.add(defaultTime);
        ret.add(defaultPlace);
        break;
    }
    return ret;
  }

  private String formatQuestion(String questionFormat, Event event) {
    String msg = "";
    if (event.topic().equals("")) {
      msg = String.format(questionFormat,
              event.startTime().format(ofPattern("dd.MM")) + "(" + event.dayOfWeek() + ")",
              event.startTime().format(ofPattern("HH:mm")),
              event.place() + " " + event.otherInformation());
    } else {
      msg = String.format(questionFormat,
              event.topic(),
              event.startTime().format(ofPattern("dd.MM")) + "(" + event.dayOfWeek() + ")",
              event.startTime().format(ofPattern("HH:mm")),
              event.place() + " " + event.otherInformation());
    }
    return msg.trim();
  }


}
