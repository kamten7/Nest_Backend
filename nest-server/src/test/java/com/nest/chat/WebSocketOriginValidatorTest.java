package com.nest.chat;

import com.nest.chat.core.WebSocketOriginValidator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** WebSocket 握手的 Origin 白名单：浏览器来源必须命中，非浏览器客户端（无 Origin）放行。 */
class WebSocketOriginValidatorTest {

    private final WebSocketOriginValidator validator =
            new WebSocketOriginValidator("http://localhost:5173, https://nest.example.com/");

    @Test
    void configuredOriginIsAllowed() {
        assertThat(validator.isAllowed("http://localhost:5173")).isTrue();
        assertThat(validator.isAllowed("https://nest.example.com")).isTrue();
    }

    @Test
    void originWithTrailingSlashOrDefaultPortIsNormalized() {
        assertThat(validator.isAllowed("http://localhost:5173/")).isTrue();
        assertThat(validator.isAllowed("https://nest.example.com:443")).isTrue();
    }

    @Test
    void unknownOriginIsRejected() {
        assertThat(validator.isAllowed("https://evil.example")).isFalse();
        assertThat(validator.isAllowed("http://localhost:5174")).isFalse();
    }

    @Test
    void missingOriginIsAllowedForNonBrowserClients() {
        assertThat(validator.isAllowed(null)).isTrue();
        assertThat(validator.isAllowed("   ")).isTrue();
    }

    @Test
    void opaqueNullOriginIsRejected() {
        assertThat(validator.isAllowed("null")).isFalse();
    }

    @Test
    void wechatMiniProgramOriginIsAllowed() {
        assertThat(validator.isAllowed("https://servicewechat.com/wx1234567890/12")).isTrue();
    }

    @Test
    void originLookalikeIsRejected() {
        assertThat(validator.isAllowed("https://servicewechat.com.evil.example")).isFalse();
        assertThat(validator.isAllowed("https://evil-servicewechat.com")).isFalse();
    }

    @Test
    void emptyAllowlistOnlyAcceptsNonBrowserClients() {
        WebSocketOriginValidator empty = new WebSocketOriginValidator("");
        assertThat(empty.isAllowed(null)).isTrue();
        assertThat(empty.isAllowed("http://localhost:5173")).isFalse();
    }

    @Test
    void nonHttpSchemeIsRejected() {
        assertThat(validator.isAllowed("file:///etc/passwd")).isFalse();
        assertThat(validator.isAllowed("javascript:alert(1)")).isFalse();
    }
}
