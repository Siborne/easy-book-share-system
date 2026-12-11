package com.example.bookshare.common.enums;

/**
 * 借阅记录状态。漂流复用 0/1/3/4/5，2 与 6 仅用于借阅（docs/04 D 待定项 Q-04 的临时口径）。
 */
public enum BorrowStatus {

    PENDING(0, "待审核"),
    LENT(1, "借出中"),
    RETURNING(2, "待确认归还"),
    FINISHED(3, "已完成"),
    REJECTED(4, "已拒绝"),
    CANCELED(5, "已取消"),
    OVERDUE(6, "已逾期");

    private final int code;
    private final String desc;

    BorrowStatus(int code, String desc) {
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
        for (BorrowStatus s : values()) {
            if (s.code == code) {
                return s.desc;
            }
        }
        return "未知";
    }
}
