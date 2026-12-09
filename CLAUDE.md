# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Overview

Telegram bot (Java 17, `org.telegram:telegrambots` long-polling) that creates non-anonymous attendance polls in group chats for ЧГК/quiz events and closes them automatically one hour after the event starts. User-facing text and command syntax are in Russian. Deployed to Heroku as a `worker` dyno (see `Procfile`, `system.properties`).

## Commands

```bash
./gradlew build                      # compile + run tests
./gradlew test                       # run all tests
./gradlew test --tests 'de.vinogradoff.telegrambot.chgk.poll.domain.EventTest.shouldParseShortDay'  # single test
./gradlew stage                      # Heroku build: build + copy runtime deps into build/libs
heroku local                         # run locally using Procfile; needs BOT_TOKEN in .env
```

For local runs, create a test bot via `@BotFather` and put `BOT_TOKEN=...` in `.env` (the only config; read in `Main` via `System.getenv`).

## Architecture

- `CustomPollBot.onUpdateReceived` is the single entry point. It tokenizes the message with Ant's `Commandline.translateCommandline` (so quoted arguments with spaces work), dispatches on the command prefix (`/chgk`, `/quiz`, `кимков`), and calls `createPoll` with per-command defaults: question format, poll options, default topic/time/place/extra info. A bare `/<anything>` with no args replies with usage help.
- Positional args are normalized to a fixed 6-slot list `[cmd, date, topic, time, place, other...]`, with missing slots padded with `null` so `Event.fromCmdArgs` can substitute defaults. **`/chgk` and `/quiz` insert an empty topic at index 2**, so for them users type `date time place info`; `кимков` does not, so users type `date topic time place`. The question format string's number of `%s` placeholders depends on whether topic is empty (see `formatQuestion`).
- `domain/Event.fromCmdArgs` parses the date: `dd.MM`/`d.M`, or a Russian weekday name/abbreviation resolved to the *next* occurrence (never today). A date already past this year rolls to next year. Everything after index 5 is joined into `otherInformation`.
- Auto-close: after sending the poll, a new raw `Thread` running `scheduling/ClosePoll` (its own `DefaultAbsSender`) sleeps until event start + 1h and sends `StopPoll`. This is in-memory only — pending closes are lost on restart, and times use the server's local clock (`LocalDateTime.now()`), which is assumed to be Berlin time.
- Tests (`EventTest`, JUnit 5 + AssertJ) cover only `Event` parsing; there is no bot/Telegram-level test harness.
