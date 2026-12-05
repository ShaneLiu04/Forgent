package com.simon.agentcraft.security;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * 出站 URL 校验，防止 SSRF。
 *
 * <p>用于一切由外部用户、外部 Agent 或 LLM 决定目标地址的出站请求（回调地址、Agent 注册端点、
 * 网页抓取等）。规则：仅 http/https；不允许 userinfo；主机名解析出的<strong>每一个</strong>地址都必须是公网地址。</p>
 *
 * <p>校验与实际连接之间仍存在 DNS 重绑定窗口，调用方应关闭自动重定向，并对每一跳重新校验。</p>
 */
public final class SafeUrlValidator {

    public static final int MAX_REDIRECTS = 5;

    private SafeUrlValidator() {
    }

    public static class UnsafeUrlException extends IllegalArgumentException {
        public UnsafeUrlException(String message) {
            super(message);
        }
    }

    @FunctionalInterface
    public interface Resolver {
        InetAddress[] resolve(String host) throws UnknownHostException;
    }

    private static final Resolver SYSTEM_RESOLVER = InetAddress::getAllByName;

    public static URI validate(String url) {
        return validate(url, SYSTEM_RESOLVER);
    }

    public static URI validate(String url, Resolver resolver) {
        if (url == null || url.isBlank()) {
            throw new UnsafeUrlException("URL 不能为空");
        }
        URI uri;
        try {
            uri = new URI(url.trim());
        } catch (URISyntaxException e) {
            throw new UnsafeUrlException("非法 URL");
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            throw new UnsafeUrlException("仅允许 http/https 协议");
        }
        if (uri.getRawUserInfo() != null) {
            throw new UnsafeUrlException("URL 不允许包含用户信息");
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new UnsafeUrlException("URL 缺少主机名");
        }
        String bareHost = host.startsWith("[") && host.endsWith("]") ? host.substring(1, host.length() - 1) : host;
        String lower = bareHost.toLowerCase(Locale.ROOT);
        if (lower.equals("localhost") || lower.endsWith(".localhost") || lower.endsWith(".internal")
                || lower.endsWith(".local")) {
            throw new UnsafeUrlException("禁止访问内部主机: " + host);
        }

        InetAddress[] addresses;
        try {
            addresses = resolver.resolve(bareHost);
        } catch (UnknownHostException e) {
            throw new UnsafeUrlException("无法解析主机名: " + host);
        }
        if (addresses == null || addresses.length == 0) {
            throw new UnsafeUrlException("无法解析主机名: " + host);
        }
        for (InetAddress address : addresses) {
            if (!isPublic(address)) {
                throw new UnsafeUrlException("禁止访问内网/保留地址: " + host);
            }
        }
        return uri;
    }

    /**
     * 解析重定向 Location 并重新校验。
     */
    public static URI validateRedirect(URI current, String location) {
        if (location == null || location.isBlank()) {
            throw new UnsafeUrlException("重定向缺少 Location");
        }
        return validate(current.resolve(location.trim()).toString());
    }

    static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] b = address.getAddress();
        if (address instanceof Inet4Address) {
            int b0 = b[0] & 0xFF;
            int b1 = b[1] & 0xFF;
            if (b0 == 0) {
                return false;                         // 0.0.0.0/8
            }
            if (b0 == 100 && b1 >= 64 && b1 <= 127) {
                return false;                         // 100.64.0.0/10 CGNAT
            }
            if (b0 == 192 && b1 == 0 && (b[2] & 0xFF) == 0) {
                return false;                         // 192.0.0.0/24
            }
            if (b0 == 198 && (b1 == 18 || b1 == 19)) {
                return false;                         // 198.18.0.0/15 基准测试
            }
            if (b0 == 192 && b1 == 0 && (b[2] & 0xFF) == 2) {
                return false;                         // 192.0.2.0/24 TEST-NET-1
            }
            if (b0 == 198 && b1 == 51 && (b[2] & 0xFF) == 100) {
                return false;                         // 198.51.100.0/24 TEST-NET-2
            }
            if (b0 == 203 && b1 == 0 && (b[2] & 0xFF) == 113) {
                return false;                         // 203.0.113.0/24 TEST-NET-3
            }
            if (b0 == 192 && b1 == 88 && (b[2] & 0xFF) == 99) {
                return false;                         // 192.88.99.0/24 6to4 中继
            }
            return b0 < 240;                          // 240.0.0.0/4 保留与广播
        }
        if (address instanceof Inet6Address) {
            if ((b[0] & 0xFE) == 0xFC) {
                return false;                         // fc00::/7 ULA
            }
            if (b[0] == 0x20 && b[1] == 0x01 && b[2] == 0x0d && b[3] == 0xb8) {
                return false;                         // 2001:db8::/32 文档地址
            }
            if (b[0] == 0x20 && b[1] == 0x02) {
                return false;                         // 2002::/16 6to4
            }
            if (b[0] == 0x20 && b[1] == 0x01 && b[2] == 0x00 && b[3] == 0x00) {
                return false;                         // 2001::/32 Teredo
            }
            if (isIpv4Mapped(b)) {
                try {
                    byte[] v4 = {b[12], b[13], b[14], b[15]};
                    return isPublic(InetAddress.getByAddress(v4));
                } catch (UnknownHostException e) {
                    return false;
                }
            }
        }
        return true;
    }

    private static boolean isIpv4Mapped(byte[] b) {
        if (b.length != 16) {
            return false;
        }
        for (int i = 0; i < 10; i++) {
            if (b[i] != 0) {
                return false;
            }
        }
        return (b[10] & 0xFF) == 0xFF && (b[11] & 0xFF) == 0xFF;
    }
}
