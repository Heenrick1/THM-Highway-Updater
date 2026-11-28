package com.thmbot;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Decides which chat lines the bot's chat handlers may react to.
 *
 * Every chat line shown on screen fires a ReceiveMessageEvent, including the bot's OWN notices
 * ("[Meteor] [Thm Highway Bot] ..."). If a handler reacts to a line by printing a notice that contains the
 * same words, that notice comes straight back as a new line, gets printed again, and so on until the game
 * runs out of memory (v0.1.2 crashed this way on "... please wait to teleport"). So:
 *   - lines printed by the client itself (Meteor, Baritone, this addon) are always ignored
 *   - while a handler is running, any line it causes to be printed is ignored (re-entry guard)
 */
public final class ChatFilter {
    private ChatFilter() {}

    private static boolean handling;

    /** "KitBot1 whispers: ..." - a private message from another player. */
    private static final Pattern WHISPER = Pattern.compile("^\\s*\\w{2,16} whispers(?: to you)?:", Pattern.CASE_INSENSITIVE);

    /** True when the line was printed on this computer (Meteor/Baritone/our addon), not sent by the server. */
    public static boolean fromClient(String line) {
        String t = line.stripLeading().toLowerCase(Locale.ROOT);
        return t.startsWith("[meteor]") || t.startsWith("[baritone]") || t.startsWith("[thm")
            || t.contains("[thm highway bot]") || t.contains("[thm bot]");
    }

    /** True when the line is a whisper ("name whispers: ...") from another player. */
    public static boolean isWhisper(String line) {
        return WHISPER.matcher(line).find();
    }

    /**
     * Runs a chat handler for one line, unless the line came from the client itself or is being printed by
     * another handler right now. Nothing a handler prints can reach a handler again.
     */
    public static void handle(String line, java.util.function.Consumer<String> handler) {
        if (handling || line == null || fromClient(line)) return;
        handling = true;
        try {
            handler.accept(line);
        } finally {
            handling = false;
        }
    }

    /** Shortens a chat line for the log so one odd line can never write megabytes. */
    public static String shorten(String line) {
        String s = line.replace('\n', ' ');
        return s.length() > 200 ? s.substring(0, 200) + "..." : s;
    }
}
