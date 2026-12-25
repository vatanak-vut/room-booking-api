package com.scholarar.roombooking.notification;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class NotificationConfigTest {

    @EnableConfigurationProperties(TelegramProperties.class)
    static class Properties {
    }

    private final ApplicationContextRunner app = new ApplicationContextRunner()
            .withUserConfiguration(NotificationConfig.class, Properties.class);

    @Test
    @DisplayName("N7. Token or chat id is empty -> messages only go to the log")
    void missingSetting() {
        app.withPropertyValues("notification.telegram.bot-token=", "notification.telegram.chat-id=-100200")
                .run(context -> assertThat(context).getBean(Notifier.class).isInstanceOf(LogNotifier.class));
        app.withPropertyValues("notification.telegram.bot-token=123:ABC", "notification.telegram.chat-id=")
                .run(context -> assertThat(context).getBean(Notifier.class).isInstanceOf(LogNotifier.class));
    }

    @Test
    @DisplayName("N8. Both are set -> messages go to Telegram")
    void bothSet() {
        app.withPropertyValues("notification.telegram.bot-token=123:ABC", "notification.telegram.chat-id=-100200")
                .run(context -> assertThat(context).getBean(Notifier.class).isInstanceOf(TelegramNotifier.class));
    }
}
