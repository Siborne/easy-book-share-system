package com.example.bookshare.common;

/**
 * Redis Key 统一出口，禁止业务代码里散落字符串（T-309）。
 */
public final class RedisKeys {

    private RedisKeys() {
    }

    /** 图形验证码，TTL 120s */
    public static final String CAPTCHA = "captcha:";

    /** 图书详情缓存，TTL 10min */
    public static final String BOOK_DETAIL = "book:detail:";

    /** 图书浏览量增量，定时回写 */
    public static final String BOOK_VIEW = "book:view:";

    /** 热门排行 ZSet */
    public static final String BOOK_HOT_RANK = "book:hot:rank";

    /** 图书列表版本号 */
    public static final String BOOK_LIST_VERSION = "book:list:ver";

    /** 首页聚合 */
    public static final String HOME_INDEX = "home:index";

    /** 分类全量 */
    public static final String CATEGORY_ALL = "category:all";

    /** 未读消息数 */
    public static final String USER_UNREAD = "user:unread:";

    /** 借阅申请防重锁，TTL 10s */
    public static final String BORROW_LOCK = "borrow:lock:";

    /** 登录失败计数，TTL 15min */
    public static final String LOGIN_FAIL = "login:fail:";

    /** 登录锁定标记，TTL 15min */
    public static final String LOGIN_LOCK = "login:lock:";

    /** MQ 消费幂等键，TTL 24h */
    public static final String MSG_IDEM = "msg:idem:";

    /** 借阅通知去重，避免同一记录同一场景重复发信 */
    public static final String BORROW_NOTIFY = "borrow:notify:";

    /** 列表缓存重建互斥锁，TTL 10s */
    public static final String BOOK_LIST_REBUILD = "book:list:rebuild:";

    /** 前台公告列表缓存前缀 */
    public static final String NOTICE_FRONT = "notice:front:";

    public static String captcha(String uuid) {
        return CAPTCHA + uuid;
    }

    public static String bookDetail(Long bookId) {
        return BOOK_DETAIL + bookId;
    }

    public static String bookView(Long bookId) {
        return BOOK_VIEW + bookId;
    }

    public static String userUnread(Long userId) {
        return USER_UNREAD + userId;
    }

    public static String borrowLock(Long bookId, Long userId) {
        return BORROW_LOCK + bookId + ":" + userId;
    }

    public static String loginFail(String username) {
        return LOGIN_FAIL + username;
    }

    public static String loginLock(String username) {
        return LOGIN_LOCK + username;
    }

    public static String messageIdem(String messageId) {
        return MSG_IDEM + messageId;
    }

    public static String borrowNotify(Long recordId, String scene) {
        return BORROW_NOTIFY + recordId + ":" + scene;
    }

    public static String bookListCache(String version, String normalizedQuery) {
        return "book:list:v" + version + ":" + normalizedQuery;
    }

    public static String bookListRebuildLock(String cacheKey) {
        return BOOK_LIST_REBUILD + cacheKey;
    }

    public static String noticeFront(int limit) {
        return NOTICE_FRONT + limit;
    }
}
