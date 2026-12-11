package com.example.bookshare.service;

import org.springframework.security.core.userdetails.UserDetailsService;

/**
 * 用户业务契约。
 *
 * <p>继承 Spring Security 的 {@link UserDetailsService}，把"登录时装配用户、角色、权限" 视为业务逻辑，
 * 由 service 层实现，安全包只保留主体对象与工具。
 */
public interface SysUserService extends UserDetailsService {
}
