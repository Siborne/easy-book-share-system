package com.example.bookshare.web.handler;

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
public class LoginFailureHandler implements AuthenticationFailureHandler {

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        String message = "用户名或密码错误";
        if (exception instanceof DisabledException) {
            message = "账号已被禁用";
        } else if (exception instanceof LockedException) {
            message = exception.getMessage();
        } else if (!(exception instanceof BadCredentialsException)) {
            message = "登录失败，请稍后重试";
        }
        response.sendRedirect(request.getContextPath() + "/login?error="
                + URLEncoder.encode(message, "UTF-8"));
    }
}
