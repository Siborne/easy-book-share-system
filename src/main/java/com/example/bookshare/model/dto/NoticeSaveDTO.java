package com.example.bookshare.model.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;

/**
 * 公告新增/编辑表单。正文上限 5000 字（FR-BASE-05）。
 */
@Data
public class NoticeSaveDTO {

    private Long id;

    @NotBlank(message = "公告标题不能为空")
    @Size(max = 100, message = "公告标题不能超过 100 字")
    private String title;

    @Size(max = 5000, message = "公告正文不能超过 5000 字")
    private String content;

    private Integer topFlag = 0;

    private Integer status = 1;
}
