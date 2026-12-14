package com.nest.support;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/** 登录限流的客户端 IP 解析：只有可信代理转发的 X-Forwarded-For 才被采信。 */
class ClientIpResolverTest {

    private static final String TRUSTED = "127.0.0.1,::1,172.16.0.0/12,10.0.0.0/8";

    private final ClientIpResolver resolver = new ClientIpResolver(TRUSTED);

    private MockHttpServletRequest request(String remoteAddr, String xff) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(remoteAddr);
        if (xff != null) {
            request.addHeader("X-Forwarded-For", xff);
        }
        return request;
    }

    @Test
    void untrustedPeerCannotSpoofXff() {
        MockHttpServletRequest request = request("203.0.113.7", "1.1.1.1");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.7");
    }

    @Test
    void trustedPeerTakesRightmostUntrustedAddress() {
        MockHttpServletRequest request = request("127.0.0.1", "6.6.6.6, 198.51.100.23");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.23");
    }

    @Test
    void trustedPeerSkipsTrustedHopsFromRight() {
        // 172.18.0.4 是 nginx -> 172.16.0.0/12 可信；再往左的 172.18.0.3 也是代理；198.51.100.9 才是客户端
        MockHttpServletRequest request = request("172.18.0.5", "198.51.100.9, 172.18.0.3, 172.18.0.4");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.9");
    }

    @Test
    void trustedPeerWithoutForwardedHeadersFallsBackToRemoteAddr() {
        assertThat(resolver.resolve(request("172.18.0.5", null))).isEqualTo("172.18.0.5");
    }

    @Test
    void malformedXffEntriesAreIgnored() {
        MockHttpServletRequest request = request("127.0.0.1", "not-an-ip, 198.51.100.23");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.23");
    }

    @Test
    void ipv6LoopbackIsTrusted() {
        MockHttpServletRequest request = request("0:0:0:0:0:0:0:1", "198.51.100.23");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.23");
    }

    @Test
    void xRealIpIsUsedWhenForwardedForIsAbsentBehindTrustedProxy() {
        MockHttpServletRequest request = request("127.0.0.1", null);
        request.addHeader("X-Real-IP", "198.51.100.23");

        assertThat(resolver.resolve(request)).isEqualTo("198.51.100.23");
    }

    @Test
    void untrustedPeerCannotUseXRealIpEither() {
        MockHttpServletRequest request = request("203.0.113.7", null);
        request.addHeader("X-Real-IP", "1.1.1.1");

        assertThat(resolver.resolve(request)).isEqualTo("203.0.113.7");
    }

    @Test
    void emptyTrustedListNeverTrustsForwardedHeaders() {
        ClientIpResolver strict = new ClientIpResolver("");
        MockHttpServletRequest request = request("127.0.0.1", "198.51.100.23");

        assertThat(strict.resolve(request)).isEqualTo("127.0.0.1");
    }
}
