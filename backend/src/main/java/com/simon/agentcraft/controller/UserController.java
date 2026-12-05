package com.simon.agentcraft.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.entity.SysLoginLog;
import com.simon.agentcraft.entity.SysUser;
import com.simon.agentcraft.entity.dto.BindEmailDTO;
import com.simon.agentcraft.entity.dto.BindPhoneDTO;
import com.simon.agentcraft.entity.dto.ChangePasswordDTO;
import com.simon.agentcraft.entity.dto.LoginDTO;
import com.simon.agentcraft.entity.dto.RegisterDTO;
import com.simon.agentcraft.entity.dto.ResetPasswordDTO;
import com.simon.agentcraft.entity.dto.SendBindCodeDTO;
import com.simon.agentcraft.entity.dto.SendCodeDTO;
import com.simon.agentcraft.entity.dto.UserUpdateDTO;
import com.simon.agentcraft.entity.vo.LoginVO;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.common.utils.JwtUtils;
import com.simon.agentcraft.security.JwtAuthenticationFilter;
import com.simon.agentcraft.security.TokenRevocationService;
import com.simon.agentcraft.service.UserService;
import io.jsonwebtoken.Claims;
import org.springframework.beans.factory.annotation.Value;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;

/**
 * 用户管理接口
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final JwtUtils jwtUtils;
    private final TokenRevocationService tokenRevocationService;

    /** HTTPS 部署时必须开启，令 Cookie 只经加密通道传输 */
    @Value("${agentcraft.security.cookie-secure:false}")
    private boolean cookieSecure;

    // ==================== 找回密码（无需登录）====================

    /**
     * 发送找回密码验证码
     */
    @PostMapping("/forgot-password/send-code")
    public Result<String> sendResetCode(@Valid @RequestBody SendCodeDTO dto) {
        userService.sendResetCode(dto.getUsername());
        return Result.success("验证码已发送");
    }

    /**
     * 验证码校验并重置密码
     */
    @PostMapping("/forgot-password/reset")
    public Result<String> resetPassword(@Valid @RequestBody ResetPasswordDTO dto) {
        userService.resetPassword(dto);
        return Result.success("密码重置成功");
    }

    // ==================== 登录注册 ====================

    /**
     * 用户登录
     * <p>登录成功后除返回 Token 外，还会写入 HttpOnly Cookie，
     * 供 SSE 等无法自定义 Header 的场景使用，避免 Token 暴露在 URL 参数中。</p>
     */
    @PostMapping("/login")
    public Result<LoginVO> login(@Valid @RequestBody LoginDTO dto,
                                 HttpServletRequest request,
                                 HttpServletResponse response) {
        LoginVO loginVO = userService.login(dto, request);
        addTokenCookie(response, loginVO.getToken());
        return Result.success(loginVO);
    }

    private void addTokenCookie(HttpServletResponse response, String token) {
        response.addHeader("Set-Cookie", buildTokenCookie(token, jwtUtils.getExpirationMs() / 1000));
    }

    String buildTokenCookie(String value, long maxAgeSeconds) {
        return String.format(Locale.ROOT, "%s=%s; Path=/; Max-Age=%d; HttpOnly; SameSite=Lax%s",
                JwtAuthenticationFilter.COOKIE_NAME, value, maxAgeSeconds, cookieSecure ? "; Secure" : "");
    }

    /**
     * 退出登录：吊销当前令牌并清除 Cookie。
     */
    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        String token = JwtAuthenticationFilter.extractToken(request);
        if (token != null) {
            try {
                Claims claims = jwtUtils.parseToken(token);
                tokenRevocationService.revoke(claims.getId(), claims.getExpiration());
            } catch (Exception ignored) {
                // 令牌已过期或无效时无需吊销，直接清理 Cookie
            }
        }
        response.addHeader("Set-Cookie", buildTokenCookie("", 0));
        return Result.success();
    }

    /**
     * 用户注册
     */
    @PostMapping("/register")
    public Result<Void> register(@Valid @RequestBody RegisterDTO dto) {
        userService.register(dto);
        return Result.success();
    }

    /**
     * 获取当前用户信息
     */
    @GetMapping("/info")
    public Result<SysUser> getCurrentUser() {
        return Result.success(userService.getCurrentUser());
    }

    /**
     * 更新用户信息
     */
    @PutMapping("/info")
    public Result<Void> updateUser(@RequestBody @Valid UserUpdateDTO dto) {
        userService.updateUser(dto);
        return Result.success();
    }

    /**
     * 修改当前登录用户密码
     */
    @PutMapping("/password")
    public Result<Void> changePassword(@RequestBody @Valid ChangePasswordDTO dto) {
        userService.changePassword(dto);
        return Result.success();
    }

    /**
     * 上传头像
     */
    @PostMapping("/avatar")
    public Result<String> uploadAvatar(@RequestParam("file") MultipartFile file) {
        String avatarUrl = userService.uploadAvatar(file);
        return Result.success("头像更新成功", avatarUrl);
    }

    /**
     * 更新用户偏好
     */
    @PutMapping("/preference")
    public Result<Void> updatePreference(@RequestBody String preference) {
        userService.updatePreference(preference);
        return Result.success();
    }

    // ==================== 账号绑定 ====================

    /**
     * 发送绑定验证码（手机号/邮箱）
     */
    @PostMapping("/bind-code")
    public Result<Void> sendBindCode(@Valid @RequestBody SendBindCodeDTO dto) {
        userService.sendBindCode(dto);
        return Result.success();
    }

    /**
     * 绑定手机号
     */
    @PostMapping("/bind-phone")
    public Result<Void> bindPhone(@Valid @RequestBody BindPhoneDTO dto) {
        userService.bindPhone(dto);
        return Result.success();
    }

    /**
     * 绑定邮箱
     */
    @PostMapping("/bind-email")
    public Result<Void> bindEmail(@Valid @RequestBody BindEmailDTO dto) {
        userService.bindEmail(dto);
        return Result.success();
    }

    /**
     * 查询当前用户登录日志
     */
    @GetMapping("/login-logs")
    public Result<PageVO<SysLoginLog>> listLoginLogs(
            @RequestParam(value = "current", defaultValue = "1") Integer current,
            @RequestParam(value = "size", defaultValue = "20") Integer size) {
        Page<SysLoginLog> page = userService.listLoginLogs(
                Math.max(current, 1), Math.min(Math.max(size, 1), 100));
        return Result.success(PageVO.of(page));
    }

    // ==================== 管理员接口 ====================

    /**
     * 分页查询用户列表
     */
    @GetMapping("/list")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<PageVO<SysUser>> listUsers(
            @RequestParam(value = "current", defaultValue = "1") Integer current,
            @RequestParam(value = "size", defaultValue = "10") Integer size,
            @RequestParam(value = "keyword", required = false) String keyword) {
        Page<SysUser> page = userService.listUsers(current, size, keyword);
        return Result.success(PageVO.of(page));
    }

    /**
     * 修改用户状态
     */
    @PutMapping("/{userId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> updateUserStatus(@PathVariable Long userId, @RequestParam("status") Integer status) {
        userService.updateUserStatus(userId, status);
        return Result.success();
    }

    /**
     * 修改用户角色
     */
    @PutMapping("/{userId}/role")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> updateUserRole(@PathVariable Long userId, @RequestParam("role") String role) {
        userService.updateUserRole(userId, role);
        return Result.success();
    }
}
