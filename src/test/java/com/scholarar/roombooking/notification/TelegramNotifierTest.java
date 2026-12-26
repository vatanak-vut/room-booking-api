package com.scholarar.roombooking.notification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

// The mock server answers instead of Telegram, so nothing leaves this computer.
@ExtendWith(OutputCaptureExtension.class)
class TelegramNotifierTest {

    private static final String TOKEN = "123456:TEST-TOKEN";
    private static final String URL = "https://api.telegram.org/bot" + TOKEN + "/sendMessage";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer telegram = MockRestServiceServer.bindTo(builder).build();
    private final TelegramNotifier notifier =
            new TelegramNotifier(builder, new TelegramProperties(TOKEN, "-100200", null));

    @Test
    @DisplayName("N4. Normal send -> POST to sendMessage with the chat id and text")
    void sendsMessage() {
        telegram.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.chat_id").value("-100200"))
                .andExpect(jsonPath("$.parse_mode").value("HTML"))
                .andExpect(jsonPath("$.text").value("✅ New booking\nRoom <A> & B"))
                .andRespond(withSuccess("{\"ok\":true}", MediaType.APPLICATION_JSON));

        notifier.send("✅ New booking\nRoom <A> & B");

        telegram.verify();
    }

    @Test
    @DisplayName("N5. Telegram answers with an error -> warning with its reason, no token")
    void telegramRefuses(CapturedOutput output) {
        telegram.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"ok\":false,\"description\":\"Forbidden: bot was kicked\"}"));

        notifier.send("Hello");

        assertThat(output).contains("WARN", "403", "bot was kicked").doesNotContain(TOKEN);
    }

    @Test
    @DisplayName("N6. Telegram can't be reached -> warning, no token")
    void telegramUnreachable(CapturedOutput output) {
        telegram.expect(requestTo(URL)).andRespond(withException(new IOException("Connection refused")));

        notifier.send("Hello");

        assertThat(output).contains("WARN", "Could not reach Telegram").doesNotContain(TOKEN);
    }
}
