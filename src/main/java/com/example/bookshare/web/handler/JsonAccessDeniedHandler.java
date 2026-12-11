package com.example.bookshare.web.handler;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;

/**
 * 无权限：Ajax 返回 403 JSON，页面请求跳 403 页（AC-02）。
 */
@Component
public class JsonAccessDeniedHandler implements AccessDeniedHandler {

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        if (JsonAuthEntryPoint.isAjax(request)) {
            JsonAuthEntryPoint.writeJson(response, 403, "无权限访问");
            return;
        }
        response.sendRedirect(request.getContextPath() + "/403");
    }
}
