package com.simon.agentcraft.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.common.utils.JwtUtils;
import com.simon.agentcraft.entity.SysLoginLog;
import com.simon.agentcraft.entity.SysUser;
import com.simon.agentcraft.entity.dto.BindEmailDTO;
import com.simon.agentcraft.entity.dto.BindPhoneDTO;
import com.simon.agentcraft.entity.dto.ChangePasswordDTO;
import com.simon.agentcraft.entity.dto.LoginDTO;
import com.simon.agentcraft.entity.dto.RegisterDTO;
import com.simon.agentcraft.entity.dto.ResetPasswordDTO;
import com.simon.agentcraft.entity.dto.SendBindCodeDTO;
import com.simon.agentcraft.entity.dto.UserUpdateDTO;
import com.simon.agentcraft.entity.vo.LoginVO;
import com.simon.agentcraft.mapper.SysLoginLogMapper;
import com.simon.agentcraft.mapper.SysUserMapper;
import com.simon.agentcraft.security.LoginAttemptService;
import com.simon.agentcraft.security.TokenRevocationService;
import com.simon.agentcraft.security.VerificationCodeService;
import com.simon.agentcraft.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import java.time.LocalDateTime;

/**
 * 用户服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final SysUserMapper sysUserMapper;
    private final SysLoginLogMapper sysLoginLogMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final StringRedisTemplate stringRedisTemplate;
    private final VerificationCodeService verificationCodeService;
    private final TokenRevocationService tokenRevocationService;
    private final LoginAttemptService loginAttemptService;

    @Value("${upload.path:uploads}")
    private String uploadPath;

    private static final String RESET_SCOPE = "reset";
    private static final String BIND_SCOPE_PREFIX = "bind:";

    /** 头像只允许这些格式，且按文件头魔数校验，扩展名由服务端决定（禁止 .html/.svg 造成同源存储型 XSS） */
    private static final Map<String, byte[]> IMAGE_MAGIC = Map.of(
            ".png", new byte[]{(byte) 0x89, 'P', 'N', 'G'},
            ".jpg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF},
            ".gif", new byte[]{'G', 'I', 'F', '8'}
    );

    @Override
    public LoginVO login(LoginDTO dto, HttpServletRequest request) {
        String clientIp = StringUtils.defaultIfBlank(request.getRemoteAddr(), "unknown");
        loginAttemptService.checkAllowed(dto.getUsername(), clientIp);

        SysUser user = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUsername, dto.getUsername())
                        .eq(SysUser::getDeleted, 0)
        );

        // 用户不存在与密码错误返回同一错误，避免用户名枚举
        if (user == null || !passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            loginAttemptService.recordFailure(dto.getUsername(), clientIp);
            if (user != null) {
                recordLoginLog(user.getId(), request, 0);
            }
            throw new BusinessException(ResultCode.USER_PASSWORD_ERROR);
        }

        if (Integer.valueOf(0).equals(user.getStatus())) {
            loginAttemptService.recordFailure(dto.getUsername(), clientIp);
            recordLoginLog(user.getId(), request, 0);
            throw new BusinessException(ResultCode.USER_DISABLED);
        }

        loginAttemptService.clear(dto.getUsername(), clientIp);

        // 更新最后登录时间
        user.setLastLogin(LocalDateTime.now());
        sysUserMapper.updateById(user);

        // 记录登录日志
        recordLoginLog(user.getId(), request, 1);

        String role = StringUtils.defaultIfBlank(user.getRole(), "user");
        String token = jwtUtils.generateToken(user.getId(), user.getUsername(), role);

        return LoginVO.builder()
                .token(token)
                .userId(user.getId())
                .username(user.getUsername())
                .nickname(user.getNickname())
                .avatar(user.getAvatar())
                .role(role)
                .build();
    }

    /**
     * 记录登录日志
     */
    private void recordLoginLog(Long userId, HttpServletRequest request, Integer status) {
        try {
            SysLoginLog loginLog = new SysLoginLog();
            loginLog.setUserId(userId);
            loginLog.setIp(getClientIp(request));
            loginLog.setUserAgent(StringUtils.abbreviate(request.getHeader("User-Agent"), 500));
            loginLog.setStatus(status);
            loginLog.setLoginTime(LocalDateTime.now());
            sysLoginLogMapper.insert(loginLog);
        } catch (Exception e) {
            log.warn("记录登录日志失败", e);
        }
    }

    /**
     * 获取客户端真实 IP
     */
    private String getClientIp(HttpServletRequest request) {
        String[] headers = {"X-Forwarded-For", "Proxy-Client-IP", "WL-Proxy-Client-IP", "X-Real-IP"};
        for (String header : headers) {
            String ip = request.getHeader(header);
            if (StringUtils.isNotBlank(ip) && !"unknown".equalsIgnoreCase(ip)) {
                return StringUtils.substringBefore(ip, ",").trim();
            }
        }
        return request.getRemoteAddr();
    }

    @Override
    @Transactional
    public void register(RegisterDTO dto) {
        // 检查用户名是否存在
        long usernameCount = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, dto.getUsername())
        );
        if (usernameCount > 0) {
            throw new BusinessException(ResultCode.USER_ALREADY_EXISTS);
        }

        SysUser user = new SysUser();
        user.setUsername(dto.getUsername());
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setNickname(StringUtils.isNotBlank(dto.getNickname()) ? dto.getNickname() : dto.getUsername());
        user.setRole("user");
        user.setStatus(1);

        sysUserMapper.insert(user);
        log.info("新用户注册成功: {}", dto.getUsername());
    }

    @Override
    public SysUser getCurrentUser() {
        Long userId = getCurrentUserId();
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        return user;
    }

    @Override
    @Transactional
    public void updateUser(UserUpdateDTO dto) {
        Long userId = getCurrentUserId();
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }

        if (StringUtils.isNotBlank(dto.getNickname())) {
            user.setNickname(dto.getNickname());
        }
        if (StringUtils.isNotBlank(dto.getAvatar())) {
            user.setAvatar(dto.getAvatar());
        }
        if (dto.getPhone() != null) {
            user.setPhone(dto.getPhone());
        }
        if (dto.getEmail() != null) {
            user.setEmail(dto.getEmail());
        }
        if (StringUtils.isNotBlank(dto.getPreference())) {
            validatePreference(dto.getPreference());
            user.setPreference(dto.getPreference());
        }

        sysUserMapper.updateById(user);
    }

    @Override
    @Transactional
    public void updatePreference(String preference) {
        validatePreference(preference);
        Long userId = getCurrentUserId();
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        user.setPreference(preference);
        sysUserMapper.updateById(user);
    }

    private void validatePreference(String preference) {
        if (preference != null && preference.length() > 16 * 1024) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "用户偏好内容不能超过 16KB");
        }
    }

    @Override
    @Transactional
    public void bindPhone(BindPhoneDTO dto) {
        Long userId = getCurrentUserId();
        verifyBindCode(dto.getPhone(), "phone", dto.getCode());

        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }

        // 检查手机号是否已被其他用户绑定
        SysUser existing = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getPhone, dto.getPhone())
                        .eq(SysUser::getDeleted, 0)
        );
        if (existing != null && !existing.getId().equals(userId)) {
            throw new BusinessException("该手机号已被其他账号绑定");
        }

        user.setPhone(dto.getPhone());
        user.setPhoneVerified(1);
        sysUserMapper.updateById(user);
        log.info("用户 {} 绑定手机号 {}", user.getUsername(), maskPhone(dto.getPhone()));
    }

    @Override
    @Transactional
    public void bindEmail(BindEmailDTO dto) {
        Long userId = getCurrentUserId();
        verifyBindCode(dto.getEmail(), "email", dto.getCode());

        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }

        // 检查邮箱是否已被其他用户绑定
        SysUser existing = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getEmail, dto.getEmail())
                        .eq(SysUser::getDeleted, 0)
        );
        if (existing != null && !existing.getId().equals(userId)) {
            throw new BusinessException("该邮箱已被其他账号绑定");
        }

        user.setEmail(dto.getEmail());
        user.setEmailVerified(1);
        sysUserMapper.updateById(user);
        log.info("用户 {} 绑定邮箱 {}", user.getUsername(), maskEmail(dto.getEmail()));
    }

    @Override
    public void sendBindCode(SendBindCodeDTO dto) {
        verificationCodeService.issue(BIND_SCOPE_PREFIX + dto.getType(), dto.getTarget());
    }

    private void verifyBindCode(String target, String type, String code) {
        verificationCodeService.verify(BIND_SCOPE_PREFIX + type, target, code);
    }

    @Override
    public Page<SysLoginLog> listLoginLogs(Integer current, Integer size) {
        Long userId = getCurrentUserId();
        Page<SysLoginLog> page = new Page<>(Math.max(current, 1), Math.min(Math.max(size, 1), 100));
        LambdaQueryWrapper<SysLoginLog> wrapper = new LambdaQueryWrapper<SysLoginLog>()
                .eq(SysLoginLog::getUserId, userId)
                .orderByDesc(SysLoginLog::getLoginTime);
        return sysLoginLogMapper.selectPage(page, wrapper);
    }

    @Override
    public Page<SysUser> listUsers(Integer current, Integer size, String keyword) {
        Page<SysUser> page = new Page<>(Math.max(current, 1), Math.min(Math.max(size, 1), 100));
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getDeleted, 0)
                .orderByDesc(SysUser::getCreateTime);

        if (StringUtils.isNotBlank(keyword)) {
            wrapper.and(w -> w
                    .like(SysUser::getUsername, keyword)
                    .or().like(SysUser::getNickname, keyword)
                    .or().like(SysUser::getPhone, keyword)
                    .or().like(SysUser::getEmail, keyword)
            );
        }

        return sysUserMapper.selectPage(page, wrapper);
    }

    @Override
    @Transactional
    public void updateUserStatus(Long userId, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "用户状态只能为 0 或 1");
        }
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        user.setStatus(status);
        sysUserMapper.updateById(user);
        tokenRevocationService.revokeAllForUser(userId);
    }

    @Override
    @Transactional
    public void updateUserRole(Long userId, String role) {
        if (StringUtils.isBlank(role) || !Set.of("admin", "user").contains(role.trim().toLowerCase(Locale.ROOT))) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "角色只能为 admin 或 user");
        }
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        user.setRole(role.trim().toLowerCase(Locale.ROOT));
        sysUserMapper.updateById(user);
        tokenRevocationService.revokeAllForUser(userId);
    }

    @Override
    @Transactional
    public void changePassword(ChangePasswordDTO dto) {
        Long userId = getCurrentUserId();
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }

        if (!passwordEncoder.matches(dto.getOldPassword(), user.getPassword())) {
            throw new BusinessException(ResultCode.USER_PASSWORD_ERROR);
        }

        user.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        sysUserMapper.updateById(user);
        tokenRevocationService.revokeAllForUser(userId);
        log.info("用户 {} 密码修改成功，已吊销旧令牌", user.getUsername());
    }

    @Override
    @Transactional
    public String uploadAvatar(MultipartFile file) {
        if (file.getSize() > 5 * 1024 * 1024) {
            throw new BusinessException("头像图片不能超过 5MB");
        }
        String extension = detectImageExtension(file);
        if (extension == null) {
            throw new BusinessException("只允许上传 PNG / JPEG / GIF / WebP 图片");
        }
        Long userId = getCurrentUserId();
        SysUser user = sysUserMapper.selectById(userId);
        if (user == null) throw new BusinessException(ResultCode.USER_NOT_FOUND);

        try {
            String filename = UUID.randomUUID() + extension;

            Path dir = Paths.get(uploadPath, "avatar");
            Files.createDirectories(dir);
            Path dest = dir.resolve(filename);
            file.transferTo(dest.toAbsolutePath().toFile());

            String avatarUrl = "/uploads/avatar/" + filename;
            user.setAvatar(avatarUrl);
            sysUserMapper.updateById(user);
            log.info("用户 {} 头像已保存到本地: {}", user.getUsername(), dest.toAbsolutePath());
            return avatarUrl;
        } catch (Exception e) {
            log.error("头像上传失败", e);
            throw new BusinessException("头像上传失败");
        }
    }

    static String detectImageExtension(MultipartFile file) {
        byte[] header = new byte[12];
        int read;
        try (InputStream in = file.getInputStream()) {
            read = in.readNBytes(header, 0, header.length);
        } catch (Exception e) {
            return null;
        }
        for (Map.Entry<String, byte[]> entry : IMAGE_MAGIC.entrySet()) {
            byte[] magic = entry.getValue();
            if (read < magic.length) {
                continue;
            }
            boolean match = true;
            for (int i = 0; i < magic.length; i++) {
                if (header[i] != magic[i]) {
                    match = false;
                    break;
                }
            }
            if (match) {
                return entry.getKey();
            }
        }
        // WebP 必须是 RIFF....WEBP，不能只看 RIFF 前缀（AVI/WAV 也以 RIFF 开头）
        if (read >= 12
                && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P') {
            return ".webp";
        }
        return null;
    }

    @Override
    public void sendResetCode(String username) {
        SysUser user = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUsername, username)
                        .eq(SysUser::getDeleted, 0)
        );
        // 不存在的用户名静默返回，与正常发送的响应保持一致，避免用户名枚举
        if (user == null) {
            log.info("找回密码请求的用户名不存在，已静默忽略");
            return;
        }
        verificationCodeService.issue(RESET_SCOPE, username);
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordDTO dto) {
        verificationCodeService.verify(RESET_SCOPE, dto.getUsername(), dto.getCode());

        SysUser user = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUsername, dto.getUsername())
                        .eq(SysUser::getDeleted, 0)
        );
        if (user == null) {
            throw new BusinessException("验证码错误，请重新输入");
        }

        user.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        sysUserMapper.updateById(user);
        tokenRevocationService.revokeAllForUser(user.getId());
        log.info("用户 {} 密码重置成功，已吊销旧令牌", user.getUsername());
    }

    static String maskPhone(String phone) {
        if (StringUtils.isBlank(phone)) {
            return "";
        }
        String value = phone.trim();
        if (value.length() >= 7) {
            return value.substring(0, 3) + "****" + value.substring(value.length() - 4);
        }
        return "****";
    }

    static String maskEmail(String email) {
        if (StringUtils.isBlank(email)) {
            return "";
        }
        String value = email.trim();
        int at = value.indexOf('@');
        if (at <= 0) {
            return "****";
        }
        String name = value.substring(0, at);
        String domain = value.substring(at);
        if (name.length() <= 2) {
            return name.charAt(0) + "***" + domain;
        }
        return name.charAt(0) + "***" + name.charAt(name.length() - 1) + domain;
    }

    @Override
    public Long getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        String username = authentication.getName();
        SysUser user = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username)
        );
        if (user == null) {
            throw new BusinessException(ResultCode.USER_NOT_FOUND);
        }
        return user.getId();
    }
}
