package com.example.bookshare.service;

import com.example.bookshare.model.dto.RegisterDTO;

/**
 * 认证业务契约：账号注册。
 *
 * <p>登录主体装配由 {@link SysUserService} 负责，二者职责分离。
 */
public interface AuthService {

    /**
     * 注册普通用户，密码以 BCrypt 存储并绑定默认角色。
     *
     * @param dto 注册表单
     */
    void register(RegisterDTO dto);
}
