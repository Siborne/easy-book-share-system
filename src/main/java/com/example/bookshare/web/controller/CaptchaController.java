package com.example.bookshare.web.controller;

import cn.hutool.captcha.CaptchaUtil;
import cn.hutool.captcha.LineCaptcha;
import com.example.bookshare.common.RedisKeys;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;

/**
 * 图形验证码：uuid 由前端生成后随表单提交，服务端以 captcha:{uuid} 存 Redis，120s 过期。
 */
@RestController
@RequiredArgsConstructor
public class CaptchaController {

    private final StringRedisTemplate stringRedisTemplate;

    @GetMapping("/captcha")
    public void captcha(@RequestParam String uuid, HttpServletResponse response) throws IOException {
        LineCaptcha captcha = CaptchaUtil.createLineCaptcha(120, 40, 4, 16);
        stringRedisTemplate.opsForValue()
                .set(RedisKeys.captcha(uuid), captcha.getCode(), Duration.ofMinutes(2));

        response.setContentType("image/png");
        response.setHeader("Cache-Control", "no-store, no-cache");
        captcha.write(response.getOutputStream());
    }
}
