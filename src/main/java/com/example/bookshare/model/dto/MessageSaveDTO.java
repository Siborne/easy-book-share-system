package com.example.bookshare.model.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

/**
 * 图书留言表单：最多 200 字。
 */
@Data
public class MessageSaveDTO {

    @NotNull(message = "请选择图书")
    private Long bookId;

    @NotBlank(message = "留言内容不能为空")
    @Size(max = 200, message = "留言不能超过 200 字")
    private String content;
}
