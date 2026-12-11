package com.example.bookshare.model.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class BookListVO {

    private Long id;
    private String title;
    private String author;
    private String description;
    private String coverPath;
    private Integer mode;
    private Integer status;
    private Integer viewCount;
    private Integer favoriteCount;
    private LocalDateTime createTime;
    private String categoryName;
    private String ownerName;
}
