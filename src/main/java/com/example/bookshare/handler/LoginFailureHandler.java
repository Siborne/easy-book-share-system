package com.example.bookshare.handler;

import com.example.bookshare.security.LoginAttemptService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;

/**
 * 登录失败：页面提示而非白页。
 * 密码错误统一提示"用户名或密码错误"，不泄露账号是否存在（FR-AUTH-03）。
 */
@Component
@RequiredArgsConstructor
public class LoginFailureHandler implements AuthenticationFailureHandler {

    private final LoginAttemptService loginAttemptService;

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        String username = request.getParameter("username");
        String message = "用户名或密码错误";
        if (exception instanceof DisabledException) {
            message = "账号已被禁用";
        } else if (exception instanceof LockedException) {
            message = exception.getMessage();
        } else if (username != null && loginAttemptService.isLocked(username)) {
            message = "账号已锁定，请 " + loginAttemptService.remainingLockMinutes(username) + " 分钟后重试";
        } else if (!(exception instanceof BadCredentialsException)) {
            message = "登录失败，请稍后重试";
        } else if (username != null
                && loginAttemptService.recordFailure(username) >= LoginAttemptService.MAX_FAILURES) {
            message = "连续失败 " + LoginAttemptService.MAX_FAILURES + " 次，账号已锁定 15 分钟";
        }
        response.sendRedirect(request.getContextPath() + "/login?error="
                + URLEncoder.encode(message, "UTF-8"));
    }
}
