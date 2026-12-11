package com.example.bookshare.handler;

import com.example.bookshare.common.RedisKeys;
import com.example.bookshare.security.LoginUser;
import com.example.bookshare.security.LoginAttemptService;
import com.example.bookshare.service.MenuService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 登录成功：装配动态菜单到会话、清零失败计数、回跳原地址。
 */
@Component
@RequiredArgsConstructor
public class LoginSuccessHandler extends SavedRequestAwareAuthenticationSuccessHandler {

    private final MenuService menuService;
    private final StringRedisTemplate stringRedisTemplate;
    private final LoginAttemptService loginAttemptService;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws ServletException, IOException {
        LoginUser user = (LoginUser) authentication.getPrincipal();
        request.getSession().setAttribute("menus", menuService.buildNav(user));
        request.getSession().setAttribute("loginUser", user);
        stringRedisTemplate.delete(RedisKeys.loginFail(user.getUsername()));
        loginAttemptService.clear(user.getUsername());
        super.onAuthenticationSuccess(request, response, authentication);
    }
}
