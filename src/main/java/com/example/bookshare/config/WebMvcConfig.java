package com.example.bookshare.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 上传目录静态映射：/upload/book/** → upload.dir
 * 路径末尾必须带分隔符，否则 Spring 会把最后一段当文件名（技术文档 §13.2 常见问题）。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Value("${upload.dir}")
    private String uploadDir;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        String location = uploadDir.endsWith("/") || uploadDir.endsWith("\\")
                ? uploadDir
                : uploadDir + "/";
        registry.addResourceHandler("/upload/book/**")
                .addResourceLocations("file:" + location);
    }
}
