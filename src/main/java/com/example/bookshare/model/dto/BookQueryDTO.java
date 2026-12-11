package com.example.bookshare.model.dto;

import lombok.Data;

/**
 * 图书列表查询条件。page 从 1 开始，size 上限 100。
 */
@Data
public class BookQueryDTO {

    private String keyword;
    private Long categoryId;
    private Integer mode;
    private Integer status;
    private Long ownerId;
    /** create | hot | favorite */
    private String sort = "create";
    private Integer page = 1;
    private Integer size = 12;

    public int safePage() {
        return page == null || page < 1 ? 1 : page;
    }

    public int safeSize() {
        if (size == null || size < 1) {
            return 12;
        }
        return Math.min(size, 100);
    }

    public String safeSort() {
        if ("hot".equals(sort) || "favorite".equals(sort)) {
            return sort;
        }
        return "create";
    }
}
