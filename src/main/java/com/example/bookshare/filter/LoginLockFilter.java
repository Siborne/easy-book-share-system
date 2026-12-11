package com.example.bookshare.filter;

import cn.hutool.core.util.StrUtil;
import com.example.bookshare.security.LoginAttemptService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;

/**
 * 锁定拦截：在验证码通过之后、密码校验之前判断账号是否处于锁定期（Q-07）。
 * 锁定期间即使密码正确也不放行。
 */
@Component
@RequiredArgsConstructor
public class LoginLockFilter extends OncePerRequestFilter {

    private final LoginAttemptService loginAttemptService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if (!"/doLogin".equals(request.getRequestURI())
                || !"POST".equalsIgnoreCase(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }
        String username = request.getParameter("username");
        if (StrUtil.isNotBlank(username) && loginAttemptService.isLocked(username)) {
            String message = "账号已锁定，请 "
                    + loginAttemptService.remainingLockMinutes(username) + " 分钟后重试";
            response.sendRedirect(request.getContextPath() + "/login?error="
                    + URLEncoder.encode(message, "UTF-8"));
            return;
        }
        chain.doFilter(request, response);
    }
}
