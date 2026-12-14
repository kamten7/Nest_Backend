package com.nest.chat;

import com.nest.chat.core.ChatAccountChecker;
import com.nest.chat.core.WebSocketOriginValidator;
import com.nest.chat.netty.NettyHandshakeAuthHandler;
import com.nest.chat.netty.NettyWebSocketServer;
import com.nest.constant.JwtConstant;
import com.nest.utils.JwtUtil;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.DefaultFullHttpRequest;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.FullHttpResponse;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpResponseStatus;
import io.netty.handler.codec.http.HttpVersion;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Netty 握手 Origin 校验：白名单外的浏览器来源直接 403，且不绑定身份。 */
class NettyHandshakeOriginTest {

    @BeforeAll
    static void initSecrets() {
        JwtConstant.initSecrets("test-admin-secret", "test-user-secret");
    }

    private static final ChatAccountChecker ALLOW_ALL = (type, id) -> true;
    private static final WebSocketOriginValidator VALIDATOR =
            new WebSocketOriginValidator("http://localhost:5173");

    private FullHttpRequest request(String origin) {
        String token = JwtUtil.createToken(JwtConstant.userSecretKey(), 60_000L, Map.of("userId", 5L));
        DefaultFullHttpRequest request = new DefaultFullHttpRequest(HttpVersion.HTTP_1_1, HttpMethod.GET,
                "/ws/chat/tenant/5?token=" + token, Unpooled.EMPTY_BUFFER);
        if (origin != null) {
            request.headers().set(HttpHeaderNames.ORIGIN, origin);
        }
        return request;
    }

    @Test
    void foreignOriginRejectedWith403AndNoIdentity() {
        EmbeddedChannel channel = new EmbeddedChannel(
                new NettyHandshakeAuthHandler("/ws/chat", ALLOW_ALL, VALIDATOR));

        channel.writeInbound(request("https://evil.example"));

        FullHttpResponse response = channel.readOutbound();
        assertThat(response).isNotNull();
        assertThat(response.status()).isEqualTo(HttpResponseStatus.FORBIDDEN);
        assertThat(channel.attr(NettyWebSocketServer.ATTR_USER_ID).get()).isNull();
        response.release();
        channel.finishAndReleaseAll();
    }

    @Test
    void allowedOriginPassesAuthAndBindsIdentity() {
        EmbeddedChannel channel = new EmbeddedChannel(
                new NettyHandshakeAuthHandler("/ws/chat", ALLOW_ALL, VALIDATOR));

        channel.writeInbound(request("http://localhost:5173"));

        assertThat(channel.attr(NettyWebSocketServer.ATTR_USER_ID).get()).isEqualTo(5L);
        assertThat(channel.attr(NettyWebSocketServer.ATTR_USER_TYPE).get()).isEqualTo("tenant");
        Object outbound = channel.readOutbound();
        assertThat(outbound).isNull();
        channel.finishAndReleaseAll();
    }

    @Test
    void missingOriginStillPassesOriginCheckButRequiresValidToken() {
        EmbeddedChannel channel = new EmbeddedChannel(
                new NettyHandshakeAuthHandler("/ws/chat", ALLOW_ALL, VALIDATOR));

        channel.writeInbound(request(null));

        // 无 Origin 放行来源校验，继续走 JWT 鉴权；token 有效所以通过
        assertThat(channel.attr(NettyWebSocketServer.ATTR_USER_ID).get()).isEqualTo(5L);
        channel.finishAndReleaseAll();
    }
}
