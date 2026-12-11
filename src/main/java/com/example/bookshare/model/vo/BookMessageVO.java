package com.example.bookshare.model.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 图书留言展示视图。
 */
@Data
public class BookMessageVO {

    private Long id;
    private Long bookId;
    private Long userId;
    private String userName;
    private String content;
    private Integer status;
    private LocalDateTime createTime;
    private String bookTitle;
}
