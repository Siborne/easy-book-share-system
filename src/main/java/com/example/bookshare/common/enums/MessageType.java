package com.example.bookshare.common.enums;

/**
 * 站内信类型。与 message_log.type 的取值一一对应，避免业务代码散落字符串。
 */
public enum MessageType {

    BORROW_APPLY("BORROW_APPLY", "借阅申请"),
    BORROW_AUDIT("BORROW_AUDIT", "审核结果"),
    OVERDUE("OVERDUE", "逾期提醒"),
    SYSTEM("SYSTEM", "系统通知");

    private final String code;
    private final String desc;

    MessageType(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public String getCode() {
        return code;
    }

    public String getDesc() {
        return desc;
    }
}
