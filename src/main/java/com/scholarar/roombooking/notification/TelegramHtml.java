package com.scholarar.roombooking.notification;

// Telegram refuses a message with a stray <, > or &, so all typed text goes through here (A55)
final class TelegramHtml {

    private TelegramHtml() {
    }

    static String safe(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    static String bold(String text) {
        return "<b>" + safe(text) + "</b>";
    }

    static String quote(String text) {
        return "<blockquote>" + safe(text) + "</blockquote>";
    }

    // Takes text that is already safe, because it may hold a bold name
    static String crossedOut(String safeHtml) {
        return "<s>" + safeHtml + "</s>";
    }
}
