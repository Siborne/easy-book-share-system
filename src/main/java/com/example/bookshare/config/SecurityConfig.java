package com.example.bookshare.config;

import com.example.bookshare.filter.CaptchaFilter;
import com.example.bookshare.filter.LoginLockFilter;
import com.example.bookshare.handler.JsonAccessDeniedHandler;
import com.example.bookshare.handler.JsonAuthEntryPoint;
import com.example.bookshare.handler.LoginFailureHandler;
import com.example.bookshare.handler.LoginSuccessHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableGlobalMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * 安全配置：URL 级授权 + 方法级授权（@PreAuthorize）+ Service 归属校验，三层防护。
 * 注意放行粒度：详情页单独放行，写操作不放在 permitAll 里（技术文档 §6.2 提醒）。
 */
@Configuration
@EnableWebSecurity
@EnableGlobalMethodSecurity(prePostEnabled = true)
@RequiredArgsConstructor
public class SecurityConfig {

    private final CaptchaFilter captchaFilter;
    private final LoginLockFilter loginLockFilter;
    private final LoginSuccessHandler successHandler;
    private final LoginFailureHandler failureHandler;
    private final JsonAuthEntryPoint authEntryPoint;
    private final JsonAccessDeniedHandler accessDeniedHandler;

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http.authorizeRequests()
                .antMatchers("/", "/index", "/book/list", "/book/detail/**",
                        "/notice/**", "/login", "/register", "/captcha",
                        "/css/**", "/js/**", "/img/**", "/upload/**",
                        "/error", "/403", "/favicon.ico").permitAll()
                .antMatchers("/admin/**").hasAnyRole("ADMIN", "SUPER_ADMIN")
                .antMatchers("/user/**", "/book/publish", "/book/edit/**",
                        "/book/offline/**", "/book/delete/**")
                    .hasAnyRole("USER", "ADMIN", "SUPER_ADMIN")
                .anyRequest().authenticated()
                .and()
                .formLogin()
                    .loginPage("/login")
                    .loginProcessingUrl("/doLogin")
                    .usernameParameter("username")
                    .passwordParameter("password")
                    .successHandler(successHandler)
                    .failureHandler(failureHandler)
                    .permitAll()
                .and()
                .rememberMe()
                    .rememberMeParameter("remember-me")
                    .tokenValiditySeconds(7 * 24 * 3600)
                    .key("book-share-remember-key")
                .and()
                .logout()
                    .logoutUrl("/logout")
                    .logoutSuccessUrl("/")
                    .invalidateHttpSession(true)
                    .clearAuthentication(true)
                    .deleteCookies("JSESSIONID", "remember-me")
                .and()
                .exceptionHandling()
                    .authenticationEntryPoint(authEntryPoint)
                    .accessDeniedHandler(accessDeniedHandler);

        // 顺序即语义：验证码 → 锁定判断 → 用户名密码认证。
        // 先注册 lock 到 UPAF 之前，再把 captcha 注册到 lock 之前，两行不可交换；
        // 若改成 addFilterAfter(captcha)，lock 会与 UPAF 落在同一 order，只能靠插入顺序决定先后。
        http.addFilterBefore(loginLockFilter, UsernamePasswordAuthenticationFilter.class);
        http.addFilterBefore(captchaFilter, LoginLockFilter.class);
        return http.build();
    }
}
