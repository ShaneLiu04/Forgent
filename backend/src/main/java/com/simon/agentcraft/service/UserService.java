package com.simon.agentcraft.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simon.agentcraft.entity.SysLoginLog;
import com.simon.agentcraft.entity.SysUser;
import com.simon.agentcraft.entity.dto.BindEmailDTO;
import com.simon.agentcraft.entity.dto.BindPhoneDTO;
import com.simon.agentcraft.entity.dto.LoginDTO;
import com.simon.agentcraft.entity.dto.RegisterDTO;
import jakarta.servlet.http.HttpServletRequest;
import com.simon.agentcraft.entity.dto.SendBindCodeDTO;
import com.simon.agentcraft.entity.dto.UserUpdateDTO;
import com.simon.agentcraft.entity.vo.LoginVO;

/**
 * 用户服务接口
 */
public interface UserService {

    /**
     * 用户登录
     */
    LoginVO login(LoginDTO dto, HttpServletRequest request);

    /**
     * 用户注册
     */
    void register(RegisterDTO dto);

    /**
     * 获取当前用户信息
     */
    SysUser getCurrentUser();

    /**
     * 更新用户信息
     */
    void updateUser(UserUpdateDTO dto);

    /**
     * 更新用户偏好
     */
    void updatePreference(String preference);

    /**
     * 绑定手机号
     */
    void bindPhone(BindPhoneDTO dto);

    /**
     * 绑定邮箱
     */
    void bindEmail(BindEmailDTO dto);

    /**
     * 发送绑定验证码
     */
    void sendBindCode(SendBindCodeDTO dto);

    /**
     * 分页查询登录日志
     */
    Page<SysLoginLog> listLoginLogs(Integer current, Integer size);

    /**
     * 分页查询用户列表 (管理员)
     */
    Page<SysUser> listUsers(Integer current, Integer size, String keyword);

    /**
     * 修改用户状态 (管理员)
     */
    void updateUserStatus(Long userId, Integer status);

    /**
     * 修改用户角色 (管理员)
     */
    void updateUserRole(Long userId, String role);

    /**
     * 上传头像
     */
    String uploadAvatar(org.springframework.web.multipart.MultipartFile file);

    /**
     * 修改当前登录用户密码
     */
    void changePassword(com.simon.agentcraft.entity.dto.ChangePasswordDTO dto);

    /**
     * 发送找回密码验证码（模拟短信，实际打印到日志）
     */
    void sendResetCode(String username);

    /**
     * 校验验证码并重置密码
     */
    void resetPassword(com.simon.agentcraft.entity.dto.ResetPasswordDTO dto);

    /**
     * 获取当前登录用户ID
     */
    Long getCurrentUserId();
}
