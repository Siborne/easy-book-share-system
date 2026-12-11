package com.example.bookshare.model.dto;

import lombok.Data;

/**
 * 后台用户查询条件。
 */
@Data
public class UserQueryDTO {

    private String keyword;
    private Integer status;
    private Long page = 1L;
    private Long size = 10L;

    public Long safePage() {
        return page == null || page < 1 ? 1L : page;
    }

    public Long safeSize() {
        return size == null || size < 1 ? 10L : Math.min(size, 100L);
    }
}
