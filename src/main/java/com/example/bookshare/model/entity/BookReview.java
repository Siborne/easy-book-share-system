package com.example.bookshare.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("book_review")
public class BookReview {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long bookId;
    private Long borrowRecordId;
    private Long userId;
    private Integer rating;
    private String content;
    private Integer status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Integer deleted;
}
