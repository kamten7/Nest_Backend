package com.nest.support;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;

/**
 * 解析客户端 IP。
 *
 * <p>只有直连地址落在配置的可信代理名单（IP 或 CIDR）内时，才采信 {@code X-Forwarded-For}；
 * 取值时从右向左找第一个不是可信代理的地址（最右侧由最近的代理写入，无法被客户端伪造）。
 * 不在可信代理后面时一律使用 {@code remoteAddr}，避免客户端自填请求头绕过登录限流。
 */
@Slf4j
@Component
public class ClientIpResolver {

    private final List<Cidr> trustedProxies;

    public ClientIpResolver(@Value("${nest.security.trusted-proxies:127.0.0.1,::1}") String trustedProxies) {
        this.trustedProxies = parseTrustedProxies(trustedProxies);
        log.info("可信代理名单: {}", trustedProxies == null || trustedProxies.isBlank() ? "(空)" : trustedProxies);
    }

    /** 从当前线程绑定的 Servlet 请求解析客户端 IP；无请求上下文时返回 unknown。 */
    public String resolveCurrentRequest() {
        try {
            ServletRequestAttributes attributes =
                    (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            if (attributes == null) {
                return "unknown";
            }
            return resolve(attributes.getRequest());
        } catch (Exception e) {
            return "unknown";
        }
    }

    /** 解析单个请求的客户端 IP，永不返回 null。 */
    public String resolve(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String remoteAddr = normalize(request.getRemoteAddr());
        if (remoteAddr == null) {
            return "unknown";
        }
        if (!isTrustedProxy(remoteAddr)) {
            return remoteAddr;
        }

        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String[] parts = forwarded.split(",");
            // 从右向左：右侧是最近代理追加的地址，左侧可以被客户端任意伪造
            for (int i = parts.length - 1; i >= 0; i--) {
                String candidate = normalize(parts[i]);
                if (candidate == null || toBytes(candidate) == null) {
                    continue;
                }
                if (!isTrustedProxy(candidate)) {
                    return candidate;
                }
            }
        }

        // X-Forwarded-For 缺失或整条链都是可信代理时，退回 Nginx 写入的 X-Real-IP
        String realIp = normalize(request.getHeader("X-Real-IP"));
        if (realIp != null && toBytes(realIp) != null) {
            return realIp;
        }
        return remoteAddr;
    }

    private boolean isTrustedProxy(String ip) {
        byte[] address = toBytes(ip);
        if (address == null) {
            return false;
        }
        for (Cidr cidr : trustedProxies) {
            if (cidr.matches(address)) {
                return true;
            }
        }
        return false;
    }

    private static List<Cidr> parseTrustedProxies(String csv) {
        List<Cidr> list = new ArrayList<>();
        if (csv == null || csv.isBlank()) {
            return list;
        }
        for (String item : csv.split(",")) {
            String entry = item.trim();
            if (entry.isEmpty()) {
                continue;
            }
            try {
                String addressPart = entry;
                int prefix;
                int slash = entry.indexOf('/');
                if (slash >= 0) {
                    addressPart = entry.substring(0, slash);
                    prefix = Integer.parseInt(entry.substring(slash + 1).trim());
                } else {
                    prefix = -1;
                }
                byte[] network = toBytes(addressPart);
                if (network == null) {
                    log.warn("忽略无法解析的可信代理配置: {}", entry);
                    continue;
                }
                if (prefix < 0) {
                    prefix = network.length * 8;
                }
                if (prefix < 0 || prefix > network.length * 8) {
                    log.warn("忽略前缀长度非法的可信代理配置: {}", entry);
                    continue;
                }
                list.add(new Cidr(network, prefix));
            } catch (NumberFormatException e) {
                log.warn("忽略无法解析的可信代理配置: {}", entry);
            }
        }
        return list;
    }

    /** 只解析 IP 字面量，避免 InetAddress 对主机名发起 DNS 解析。 */
    private static byte[] toBytes(String ip) {
        if (ip == null) {
            return null;
        }
        String s = ip.trim();
        if (s.isEmpty()) {
            return null;
        }
        if (s.startsWith("[") && s.endsWith("]")) {
            s = s.substring(1, s.length() - 1);
        }
        boolean ipv4Literal = s.matches("\\d{1,3}(\\.\\d{1,3}){3}");
        if (!ipv4Literal && !s.contains(":")) {
            return null;
        }
        try {
            InetAddress address = InetAddress.getByName(s);
            return address.getAddress();
        } catch (Exception e) {
            return null;
        }
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private record Cidr(byte[] network, int prefixLength) {
        boolean matches(byte[] address) {
            if (address.length != network.length) {
                return false;
            }
            int fullBytes = prefixLength / 8;
            int remainingBits = prefixLength % 8;
            for (int i = 0; i < fullBytes; i++) {
                if (address[i] != network[i]) {
                    return false;
                }
            }
            if (remainingBits > 0) {
                int mask = (0xFF << (8 - remainingBits)) & 0xFF;
                if ((address[fullBytes] & mask) != (network[fullBytes] & mask)) {
                    return false;
                }
            }
            return true;
        }
    }
}
