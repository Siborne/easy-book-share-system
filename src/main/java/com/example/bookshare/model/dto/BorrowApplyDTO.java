package com.example.bookshare.model.dto;

import lombok.Data;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

/**
 * 借阅/漂流申请表单。
 */
@Data
public class BorrowApplyDTO {

    @NotNull(message = "请选择图书")
    private Long bookId;

    @Size(max = 200, message = "留言不能超过 200 字")
    private String remark;
}
