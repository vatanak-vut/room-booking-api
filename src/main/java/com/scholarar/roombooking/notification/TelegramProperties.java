package com.scholarar.roombooking.notification;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

// notification.telegram.* in application.yml; token and chat id come from .env (A33)
@ConfigurationProperties(prefix = "notification.telegram")
public record TelegramProperties(String botToken, String chatId, Duration timeout) {

    public TelegramProperties {
        botToken = botToken == null ? "" : botToken.strip();
        chatId = chatId == null ? "" : chatId.strip();
        timeout = timeout == null ? Duration.ofSeconds(5) : timeout;
    }

    boolean isComplete() {
        return !botToken.isEmpty() && !chatId.isEmpty();
    }
}
