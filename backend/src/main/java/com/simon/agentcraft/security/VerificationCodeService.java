package com.simon.agentcraft.security;

import com.simon.agentcraft.common.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * 一次性验证码服务（找回密码 / 绑定手机邮箱）
 *
 * <ul>
 *   <li>SecureRandom 生成，Redis 只保存 SHA-256 摘要；</li>
 *   <li>每个验证码最多尝试 {@code maxAttempts} 次，超限立即作废，杜绝在有效期内穷举；</li>
 *   <li>同一目标 60 秒内只能发送一次；</li>
 *   <li>默认不在日志输出明文验证码，仅本地开发可通过 {@code agentcraft.verification.dev-log-code=true} 打开。</li>
 * </ul>
 */
@Slf4j
@Service
public class VerificationCodeService {

    private static final String CODE_PREFIX = "verify:code:";
    private static final String ATTEMPT_PREFIX = "verify:attempt:";

    private final StringRedisTemplate redis;
    private final SecureRandom random = new SecureRandom();
    private final VerificationCodeSender sender;

    @Value("${agentcraft.verification.ttl-minutes:5}")
    private long ttlMinutes = 5;

    @Value("${agentcraft.verification.max-attempts:5}")
    private int maxAttempts = 5;

    @Value("${agentcraft.verification.resend-interval-seconds:60}")
    private long resendIntervalSeconds = 60;

    @Value("${agentcraft.verification.dev-log-code:false}")
    private boolean devLogCode;

    public VerificationCodeService(StringRedisTemplate redis,
                                   @org.springframework.beans.factory.annotation.Autowired(required = false)
                                   VerificationCodeSender sender) {
        this.redis = redis;
        this.sender = sender;
    }

    /**
     * 生成并投递验证码。
     *
     * @param scope  业务范围，例如 reset / bind:phone
     * @param target 投递目标（用户名、手机号或邮箱）
     */
    public void issue(String scope, String target) {
        String key = CODE_PREFIX + scope + ":" + target;
        Long ttl = redis.getExpire(key, TimeUnit.SECONDS);
        if (ttl != null && ttl > ttlMinutes * 60 - resendIntervalSeconds) {
            throw new BusinessException("验证码已发送，请60秒后再试");
        }
        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        redis.opsForValue().set(key, sha256(code), ttlMinutes, TimeUnit.MINUTES);
        redis.delete(ATTEMPT_PREFIX + scope + ":" + target);

        if (sender != null) {
            sender.send(scope, target, code);
        } else if (devLogCode) {
            log.warn("[VerificationCode][DEV] scope={} target={} code={}", scope, target, code);
        } else {
            log.warn("[VerificationCode] 未配置验证码投递通道（VerificationCodeSender），scope={} 的验证码无法送达", scope);
        }
    }

    /**
     * 校验验证码，成功后立即作废；失败计数超限后同样作废。
     */
    public void verify(String scope, String target, String code) {
        String key = CODE_PREFIX + scope + ":" + target;
        String attemptKey = ATTEMPT_PREFIX + scope + ":" + target;
        String saved = redis.opsForValue().get(key);
        if (saved == null) {
            throw new BusinessException("验证码已过期，请重新获取");
        }
        Long attempts = redis.opsForValue().increment(attemptKey);
        redis.expire(attemptKey, ttlMinutes, TimeUnit.MINUTES);
        if (attempts != null && attempts > maxAttempts) {
            redis.delete(key);
            throw new BusinessException("验证码错误次数过多，请重新获取");
        }
        if (code == null || !MessageDigest.isEqual(
                saved.getBytes(StandardCharsets.UTF_8), sha256(code).getBytes(StandardCharsets.UTF_8))) {
            throw new BusinessException("验证码错误，请重新输入");
        }
        redis.delete(key);
        redis.delete(attemptKey);
    }

    static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format(Locale.ROOT, "%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }
}
