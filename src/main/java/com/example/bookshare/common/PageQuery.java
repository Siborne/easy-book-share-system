package com.example.bookshare.common;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 构造分页基地址，保证空参数时也返回合法路径，参数统一 URL 编码。
 */
public final class PageQuery {

    private final String path;
    private final List<String> params = new ArrayList<>();

    private PageQuery(String path) {
        this.path = path;
    }

    public static PageQuery of(String path) {
        return new PageQuery(path);
    }

    public PageQuery add(String name, Object value) {
        if (value == null) {
            return this;
        }
        String text = String.valueOf(value);
        if (text.isEmpty()) {
            return this;
        }
        params.add(name + "=" + URLEncoder.encode(text, StandardCharsets.UTF_8));
        return this;
    }

    public String build() {
        return params.isEmpty() ? path : path + "?" + String.join("&", params);
    }
}
