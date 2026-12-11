package com.example.bookshare.model.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 我的收藏列表项：收藏时间 + 图书摘要。
 */
@Data
public class FavoriteBookVO {

    private Long id;
    private Long bookId;
    private String title;
    private String author;
    private String coverPath;
    private Integer mode;
    private Integer status;
    private Integer favoriteCount;
    private String categoryName;
    private LocalDateTime createTime;
}
