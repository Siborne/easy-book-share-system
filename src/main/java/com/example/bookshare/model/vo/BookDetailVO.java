package com.example.bookshare.model.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class BookDetailVO {

    private Long id;
    private String title;
    private String author;
    private String isbn;
    private String coverPath;
    private String description;
    private Integer mode;
    private Integer status;
    private Integer borrowDays;
    private Integer viewCount;
    private Integer favoriteCount;
    private String auditRemark;
    private Long categoryId;
    private String categoryName;
    private Long ownerId;
    private String ownerName;
    private String ownerAvatar;
    private LocalDateTime createTime;
}
