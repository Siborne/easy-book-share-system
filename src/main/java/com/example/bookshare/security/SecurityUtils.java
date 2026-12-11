package com.example.bookshare.security;

import com.example.bookshare.common.BizException;
import com.example.bookshare.common.ResultCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 当前登录用户的唯一取用入口。
 * 注意：仅取用户身份，不做权限判断；权限判断由 @PreAuthorize 与 Service 归属校验负责。
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static LoginUser currentOrNull() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof LoginUser)) {
            return null;
        }
        return (LoginUser) auth.getPrincipal();
    }

    public static LoginUser current() {
        LoginUser user = currentOrNull();
        if (user == null) {
            throw new BizException(ResultCode.UNAUTHORIZED, "请先登录");
        }
        return user;
    }

    public static Long userId() {
        return current().getId();
    }

    public static boolean isLogin() {
        return currentOrNull() != null;
    }

    public static boolean hasRole(String roleCode) {
        LoginUser user = currentOrNull();
        return user != null && user.getRoles().contains(roleCode);
    }

    public static boolean isAdmin() {
        return hasRole("ROLE_ADMIN") || hasRole("ROLE_SUPER_ADMIN");
    }
}
