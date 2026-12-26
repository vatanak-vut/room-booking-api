package com.scholarar.roombooking.notification;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

class TelegramNotifier implements Notifier {

    private static final Logger log = LoggerFactory.getLogger(TelegramNotifier.class);

    private final RestClient client;
    private final TelegramProperties properties;

    TelegramNotifier(RestClient.Builder builder, TelegramProperties properties) {
        this.client = builder.build();
        this.properties = properties;
    }

    // Never log the exception or its message: the URL in it contains the token (A56)
    @Override
    public void send(String text) {
        try {
            client.post()
                    .uri("https://api.telegram.org/bot" + properties.botToken() + "/sendMessage")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("chat_id", properties.chatId(), "text", text, "parse_mode", "HTML"))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException ex) {
            log.warn("Telegram refused the message: {} {}", ex.getStatusCode().value(), ex.getResponseBodyAsString());
        } catch (RestClientException ex) {
            log.warn("Could not reach Telegram ({})", ex.getMostSpecificCause().getClass().getSimpleName());
        }
    }
}
