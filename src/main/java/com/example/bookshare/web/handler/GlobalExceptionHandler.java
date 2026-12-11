package com.example.bookshare.web.handler;

import com.example.bookshare.common.BizException;
import com.example.bookshare.common.Result;
import com.example.bookshare.common.ResultCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.Model;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerMethod;

import javax.servlet.http.HttpServletRequest;
import java.util.stream.Collectors;

/**
 * 统一异常出口：
 * - @RestController 的请求一律返回 JSON（避免 Ajax 拿到 HTML 解析失败）
 * - 页面请求渲染 error.html（避免 500 白页）
 */
@Slf4j
@ControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BizException.class)
    public Object handleBiz(BizException e, HttpServletRequest request, Model model, HandlerMethod handler) {
        log.warn("业务异常: {}", e.getMessage());
        return render(e.getMessage(), e.getCode().getCode(), request, model, handler);
    }

    @ExceptionHandler(BindException.class)
    public Object handleValid(BindException e, HttpServletRequest request, Model model, HandlerMethod handler) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .collect(Collectors.joining("；"));
        if (msg.isEmpty()) {
            msg = "参数校验失败";
        }
        log.warn("参数校验失败: {}", msg);
        return render(msg, ResultCode.BAD_REQUEST.getCode(), request, model, handler);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public Object handleDenied(AccessDeniedException e, HttpServletRequest request, Model model,
                               HandlerMethod handler) {
        return render("无权访问该资源", ResultCode.FORBIDDEN.getCode(), request, model, handler);
    }

    @ExceptionHandler(Exception.class)
    public Object handleOther(Exception e, HttpServletRequest request, Model model, HandlerMethod handler) {
        log.error("系统异常", e);
        return render("系统繁忙，请稍后重试", ResultCode.ERROR.getCode(), request, model, handler);
    }

    private Object render(String message, int code, HttpServletRequest request,
                          Model model, HandlerMethod handler) {
        if (isJsonResponse(handler, request)) {
            Result<Void> body = Result.fail(message);
            body.setCode(code);
            return ResponseEntity.ok(body);
        }
        model.addAttribute("message", message);
        model.addAttribute("code", code);
        return "error";
    }

    private boolean isJsonResponse(HandlerMethod handler, HttpServletRequest request) {
        if (handler != null && handler.getBeanType().isAnnotationPresent(RestController.class)) {
            return true;
        }
        if ("XMLHttpRequest".equals(request.getHeader("X-Requested-With"))) {
            return true;
        }
        String accept = request.getHeader("Accept");
        return accept != null && accept.contains("application/json") && !accept.contains("text/html");
    }
}
