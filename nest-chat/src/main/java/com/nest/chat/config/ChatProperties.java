package com.nest.chat.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 聊天模块配置，对应 application.yml 的 nest.websocket.*。 */
@Data
@Component
@ConfigurationProperties(prefix = "nest.websocket")
public class ChatProperties {

    private String implementation = "jsr356";

    /**
     * 浏览器 WebSocket 握手允许的 Origin（逗号分隔）。留空时只放行不带 Origin 的非浏览器客户端。
     * 默认在 application.yml 中沿用 CORS 来源配置。
     */
    private String allowedOrigins = "";

    private Netty netty = new Netty();

    /** Netty 传输层参数。 */
    @Data
    public static class Netty {
        private int port = 8081;
        private String path = "/ws/chat";
        private int bossThreads = 1;
        private int workerThreads = 0;
        private int idleTimeoutSeconds = 60;
    }
}
