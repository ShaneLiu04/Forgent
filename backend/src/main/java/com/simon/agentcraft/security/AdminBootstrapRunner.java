package com.simon.agentcraft.security;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.entity.SysUser;
import com.simon.agentcraft.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;

/**
 * 首次启动时创建管理员账号，替代数据库脚本中写死的默认密码。
 *
 * <ul>
 *   <li>已存在任意 admin 角色用户时不做任何事；</li>
 *   <li>密码取 {@code AGENTCRAFT_ADMIN_PASSWORD}，未设置时生成 20 位随机密码并只在本次启动日志中打印一次；</li>
 *   <li>显式提供的密码少于 12 位时拒绝创建，避免弱口令上线。</li>
 * </ul>
 */
@Slf4j
@Component
@Profile("!worker")
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "agentcraft.bootstrap.admin", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AdminBootstrapRunner implements ApplicationRunner {

    static final int MIN_PASSWORD_LENGTH = 12;
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789!@#%^*-_";

    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;

    @Value("${agentcraft.bootstrap.admin.username:admin}")
    private String username;

    @Value("${agentcraft.bootstrap.admin.password:}")
    private String configuredPassword;

    @Override
    public void run(ApplicationArguments args) {
        Long adminCount = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getRole, "admin"));
        if (adminCount != null && adminCount > 0) {
            return;
        }
        Long sameName = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (sameName != null && sameName > 0) {
            log.warn("[AdminBootstrap] 不存在管理员，但用户名 {} 已被普通用户占用，请通过 AGENTCRAFT_ADMIN_USERNAME 指定其他用户名", username);
            return;
        }

        boolean generated = !StringUtils.hasText(configuredPassword);
        String password = generated ? generatePassword(20) : configuredPassword;
        if (!generated && password.length() < MIN_PASSWORD_LENGTH) {
            log.error("[AdminBootstrap] AGENTCRAFT_ADMIN_PASSWORD 少于 {} 位，拒绝创建管理员", MIN_PASSWORD_LENGTH);
            return;
        }

        SysUser admin = new SysUser();
        admin.setUsername(username);
        admin.setPassword(passwordEncoder.encode(password));
        admin.setNickname("管理员");
        admin.setRole("admin");
        admin.setStatus(1);
        sysUserMapper.insert(admin);

        if (generated) {
            log.warn("""

                    ================================================================
                     AgentCraft-Claw 已创建初始管理员（仅显示这一次）
                       用户名: {}
                       密码:   {}
                     请登录后立即修改密码；或在下次部署前设置 AGENTCRAFT_ADMIN_PASSWORD。
                    ================================================================""", username, password);
        } else {
            log.info("[AdminBootstrap] 已使用 AGENTCRAFT_ADMIN_PASSWORD 创建初始管理员: {}", username);
        }
    }

    static String generatePassword(int length) {
        SecureRandom random = new SecureRandom();
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }
}
