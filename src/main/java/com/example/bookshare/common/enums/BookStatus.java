package com.example.bookshare.common.enums;

/**
 * 图书状态。编码全系统唯一，禁止各处自定义（docs/01 §6）。
 */
public enum BookStatus {

    PENDING(0, "待审核"),
    AVAILABLE(1, "可借"),
    LENT(2, "已借出"),
    OFFLINE(3, "已下架"),
    REJECTED(4, "审核拒绝");

    private final int code;
    private final String desc;

    BookStatus(int code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public int getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }

    public static String descOf(Integer code) {
        if (code == null) {
            return "";
        }
        for (BookStatus s : values()) {
            if (s.code == code) {
                return s.desc;
            }
        }
        return "未知";
    }
}
