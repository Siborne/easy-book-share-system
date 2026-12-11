package com.example.bookshare.model.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 书评展示视图：昵称与头像由 Service 批量补充。
 */
@Data
public class BookReviewVO {

    private Long id;
    private Long bookId;
    private Long borrowRecordId;
    private Long userId;
    private String userName;
    private String userAvatar;
    private Integer rating;
    private String content;
    private Integer status;
    private LocalDateTime createTime;
    private String bookTitle;
    /** 当前用户是否仍在 24 小时可修改窗口内。 */
    private Boolean editable;

    /**
     * 详情页星级展示，避免在模板里调用字符串方法。
     *
     * @return 与评分等长的星号串
     */
    public String getStars() {
        return rating == null ? "" : "★".repeat(rating);
    }
}
