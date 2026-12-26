package com.scholarar.roombooking.notification;

public interface Notifier {

    // Telegram HTML: typed text must go through TelegramHtml first
    void send(String text);
}
