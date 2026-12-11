package com.example.bookshare.common.enums;

public enum BookMode {

    BORROW(1, "借阅"),
    DRIFT(2, "漂流");

    private final int code;
    private final String desc;

    BookMode(int code, String desc) {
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
        for (BookMode m : values()) {
            if (m.code == code) {
                return m.desc;
            }
        }
        return "未知";
    }
}
