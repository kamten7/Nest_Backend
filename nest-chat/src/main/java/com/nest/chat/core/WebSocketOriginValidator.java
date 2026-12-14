package com.nest.chat.core;

import java.net.URI;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * WebSocket 握手的 Origin 白名单校验。
 *
 * <p>浏览器发起 WebSocket 时一定会带 {@code Origin}，而同源策略不约束 WebSocket，
 * 因此必须由服务端校验来源，防止跨站 WebSocket 劫持（CSWSH）。
 * 非浏览器客户端（微信小程序原生通道、服务端）可能不带 Origin，此时沿用 token 鉴权。
 */
public final class WebSocketOriginValidator {

    private static final String WECHAT_MINIAPP_ORIGIN_HOST = "servicewechat.com";

    private final Set<String> allowedOrigins;

    public WebSocketOriginValidator(String allowedOriginsCsv) {
        Set<String> set = new LinkedHashSet<>();
        if (allowedOriginsCsv != null) {
            for (String item : allowedOriginsCsv.split(",")) {
                String normalized = normalizeOrigin(item);
                if (normalized != null) {
                    set.add(normalized);
                }
            }
        }
        this.allowedOrigins = Set.copyOf(set);
    }

    public Set<String> getAllowedOrigins() {
        return allowedOrigins;
    }

    /** 无 Origin 的非浏览器客户端放行（仍要过 JWT 鉴权）；带 Origin 时必须命中白名单。 */
    public boolean isAllowed(String origin) {
        if (origin == null || origin.isBlank()) {
            return true;
        }
        String normalized = normalizeOrigin(origin);
        if (normalized == null) {
            return false;
        }
        if (allowedOrigins.contains(normalized)) {
            return true;
        }
        return isWechatMiniProgramOrigin(normalized);
    }

    /** 微信小程序 WebSocket 的 Origin 形如 https://servicewechat.com/{appid}/{version}，host 固定。 */
    private static boolean isWechatMiniProgramOrigin(String origin) {
        try {
            String host = URI.create(origin).getHost();
            if (host == null) {
                return false;
            }
            String lower = host.toLowerCase(Locale.ROOT);
            return lower.equals(WECHAT_MINIAPP_ORIGIN_HOST) || lower.endsWith("." + WECHAT_MINIAPP_ORIGIN_HOST);
        } catch (Exception e) {
            return false;
        }
    }

    private static String normalizeOrigin(String origin) {
        if (origin == null) {
            return null;
        }
        String s = origin.trim();
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        if (s.isEmpty() || "null".equalsIgnoreCase(s)) {
            return null;
        }
        try {
            URI uri = URI.create(s);
            if (uri.getScheme() == null || uri.getHost() == null) {
                return null;
            }
            String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
            if (!scheme.equals("http") && !scheme.equals("https")) {
                return null;
            }
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            int port = uri.getPort();
            boolean defaultPort = (scheme.equals("http") && port == 80)
                    || (scheme.equals("https") && port == 443);
            StringBuilder base = new StringBuilder(scheme).append("://").append(host);
            if (port > 0 && !defaultPort) {
                base.append(':').append(port);
            }
            if (uri.getRawPath() != null && !uri.getRawPath().isEmpty()) {
                base.append(uri.getRawPath());
            }
            return base.toString();
        } catch (Exception e) {
            return null;
        }
    }
}
