package com.example.bookshare.model.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("book")
public class Book {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long ownerId;
    private Long categoryId;
    private String title;
    private String author;
    private String isbn;
    private String coverPath;
    private String description;
    /** 1借阅 2漂流 */
    private Integer mode;
    /** 0待审核 1可借 2已借出 3下架 4拒绝 */
    private Integer status;
    private Integer borrowDays;
    private String auditRemark;
    private Integer viewCount;
    private Integer favoriteCount;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Integer deleted;
}
