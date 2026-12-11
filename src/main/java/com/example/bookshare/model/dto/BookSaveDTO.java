package com.example.bookshare.model.dto;

import lombok.Data;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Data
public class BookSaveDTO {

    private Long id;

    @NotBlank(message = "书名不能为空")
    @Size(max = 100, message = "书名不能超过 100 字")
    private String title;

    @Size(max = 100, message = "作者不能超过 100 字")
    private String author;

    @Size(max = 20, message = "ISBN 不能超过 20 位")
    private String isbn;

    @NotNull(message = "请选择分类")
    private Long categoryId;

    @Size(max = 2000, message = "简介不能超过 2000 字")
    private String description;

    @NotNull(message = "请选择借阅模式")
    @Min(value = 1, message = "模式取值不合法")
    @Max(value = 2, message = "模式取值不合法")
    private Integer mode;

    @NotNull(message = "请填写可借天数")
    @Min(value = 1, message = "可借天数不能小于 1")
    @Max(value = 90, message = "可借天数不能大于 90")
    private Integer borrowDays;

    /** 已在文件上传接口保存后的相对路径；为空表示不改封面 */
    private String coverPath;
}
