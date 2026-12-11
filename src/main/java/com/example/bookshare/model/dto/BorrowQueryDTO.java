package com.example.bookshare.model.dto;

import lombok.Data;

/**
 * 借阅记录查询条件。
 */
@Data
public class BorrowQueryDTO {

    private Long bookId;
    private Long ownerId;
    private Long borrowerId;
    private Integer status;
    private Integer mode;
    private String keyword;
    private Long page = 1L;
    private Long size = 10L;

    public Long safePage() {
        return page == null || page < 1 ? 1L : page;
    }

    public Long safeSize() {
        return size == null || size < 1 ? 10L : Math.min(size, 100L);
    }
}
