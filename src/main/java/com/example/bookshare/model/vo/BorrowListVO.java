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
    /** 当前登录者是否可对这条已完成记录发表书评。 */
    private Boolean canReview;
    /** 当前登录者已发表的书评，未评价时为空。 */
    private Long reviewId;
    private Integer reviewRating;
    private String reviewContent;
    private Boolean reviewEditable;
}
