package com.example.bookshare.web.filter;

import cn.hutool.core.util.StrUtil;
import com.example.bookshare.common.RedisKeys;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;

/**
 * 登录验证码校验。只拦 POST /doLogin，校验后立即删除，保证一次性（FR-AUTH-02）。
 * 放在 UsernamePasswordAuthenticationFilter 之前。
 */
@Component
@RequiredArgsConstructor
public class CaptchaFilter extends OncePerRequestFilter {

    private final StringRedisTemplate stringRedisTemplate;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        if (!"/doLogin".equals(request.getRequestURI())
                || !"POST".equalsIgnoreCase(request.getMethod())) {
            chain.doFilter(request, response);
            return;
        }

        String uuid = request.getParameter("uuid");
        String code = request.getParameter("captcha");
        if (StrUtil.isBlank(uuid) || StrUtil.isBlank(code)) {
            reject(request, response, "请输入验证码");
            return;
        }

        String key = RedisKeys.captcha(uuid);
        String cached = stringRedisTemplate.opsForValue().get(key);
        stringRedisTemplate.delete(key);
        if (cached == null) {
            reject(request, response, "验证码已过期，请刷新");
            return;
        }
        if (!cached.equalsIgnoreCase(code.trim())) {
            reject(request, response, "验证码错误");
            return;
        }
        chain.doFilter(request, response);
    }

    private void reject(HttpServletRequest request, HttpServletResponse response, String message)
            throws IOException {
        response.sendRedirect(request.getContextPath() + "/login?error="
                + URLEncoder.encode(message, "UTF-8"));
    }
}
