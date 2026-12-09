package de.vinogradoff.telegrambot.chgk.poll.domain;

import org.telegram.telegrambots.meta.api.methods.polls.SendPoll;

public record EventPoll(Event event, SendPoll poll) {
}
