package com.example.bookshare.model.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 借阅记录列表视图：借入与收到两个视角共用，按视角填充 ownerName 或 borrowerName。
 */
@Data
public class BorrowListVO {

    private Long id;
    private Long bookId;
    private String bookTitle;
    private String bookCover;
    private Long ownerId;
    private String ownerName;
    private Long borrowerId;
    private String borrowerName;
    private Integer mode;
    private Integer status;
    private String statusName;
    private String applyRemark;
    private String auditRemark;
    private LocalDateTime applyTime;
    private LocalDateTime dueTime;
    private Integer overdueFlag;
}
