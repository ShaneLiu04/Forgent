package com.simon.agentcraft.openclaw.interop;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * 外部 Agent 回调的 HMAC-SHA256 签名（v1）。
 *
 * <pre>
 * X-Timestamp: 秒级 Unix 时间戳
 * X-Signature: hex(HMAC_SHA256(secret,
 *     agentId \n timestamp \n taskId \n status \n sha256hex(output) \n sha256hex(error)))
 * </pre>
 *
 * <p>output / error 以摘要方式参与签名，防止截获一次签名后篡改结果正文；时间戳窗口限制重放。</p>
 */
public final class CallbackSignature {

    public static final long DEFAULT_WINDOW_SECONDS = 300;
    private static final HexFormat HEX = HexFormat.of();

    private CallbackSignature() {
    }

    public static String sign(String secret, String agentId, long timestamp, AgentInteropProtocol.AgentTaskResult result) {
        String canonical = String.join("\n",
                nullToEmpty(agentId),
                Long.toString(timestamp),
                nullToEmpty(result.getTaskId()),
                nullToEmpty(result.getStatus()),
                sha256Hex(result.getOutput()),
                sha256Hex(result.getError()));
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HEX.formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 不可用", e);
        }
    }

    /**
     * @param nowSeconds 当前时间（秒），便于测试注入
     */
    public static boolean verify(String secret, String agentId, String timestampHeader, String signature,
                                 AgentInteropProtocol.AgentTaskResult result, long nowSeconds, long windowSeconds) {
        if (secret == null || secret.isBlank() || signature == null || timestampHeader == null) {
            return false;
        }
        long timestamp;
        try {
            timestamp = Long.parseLong(timestampHeader.trim());
        } catch (NumberFormatException e) {
            return false;
        }
        if (Math.abs(nowSeconds - timestamp) > windowSeconds) {
            return false;
        }
        String expected = sign(secret, agentId, timestamp, result);
        return MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.US_ASCII),
                signature.trim().toLowerCase().getBytes(StandardCharsets.US_ASCII));
    }

    static String sha256Hex(String value) {
        try {
            return HEX.formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(nullToEmpty(value).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
