package com.example.bookshare.service;

import com.example.bookshare.model.vo.BookDetailVO;

import java.util.function.Supplier;

/**
 * 图书详情缓存契约：Cache Aside + 空值标记 + 故障降级（T-1001、T-1002）。
 */
public interface BookCacheService {

    /**
     * 读取详情缓存，未命中时回源并写入。
     *
     * @param bookId 图书主键
     * @param loader 回源方法，返回 null 表示图书不存在
     * @return 详情视图，图书不存在时抛业务异常
     */
    BookDetailVO getDetail(Long bookId, Supplier<BookDetailVO> loader);

    /**
     * 图书写操作后的统一失效：详情立即删 + 10 秒后重删，列表版本递增，首页缓存清除。
     *
     * @param bookId 图书主键
     */
    void evictBook(Long bookId);

    /**
     * 只清首页聚合缓存，用于不影响图书详情的写操作。
     */
    void evictHome();
}
