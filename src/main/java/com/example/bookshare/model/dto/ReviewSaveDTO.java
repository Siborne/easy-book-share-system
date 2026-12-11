package com.example.bookshare.model.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

/**
 * 书评表单：评分 1-5，内容最多 500 字。
 */
@Data
public class ReviewSaveDTO {

    private Long id;

    @NotNull(message = "请选择借阅记录")
    private Long recordId;

    /** 发表成功后回跳的图书主键。 */
    private Long bookId;

    @NotNull(message = "请选择评分")
    @Min(value = 1, message = "评分范围为 1-5")
    @Max(value = 5, message = "评分范围为 1-5")
    private Integer rating;

    @Size(max = 500, message = "书评内容不能超过 500 字")
    private String content;
}
