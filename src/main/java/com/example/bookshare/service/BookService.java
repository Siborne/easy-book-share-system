package com.example.bookshare.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.dto.BookQueryDTO;
import com.example.bookshare.model.dto.BookSaveDTO;
import com.example.bookshare.model.entity.Book;
import com.example.bookshare.model.vo.BookDetailVO;
import com.example.bookshare.model.vo.BookListVO;

/**
 * 图书业务契约：查询、发布、编辑、审核、上下架与删除。
 */
public interface BookService {

    /**
     * 分页查询图书。
     *
     * @param query 查询条件，page 从 1 开始
     * @return 分页结果
     */
    IPage<BookListVO> page(BookQueryDTO query);

    /**
     * 首页热门榜：优先读 Redis ZSet，Redis 不可用或为空时降级按浏览量查库（T-808）。
     *
     * @param limit 返回条数
     * @return 已上架图书列表
     */
    java.util.List<BookListVO> hotBooks(int limit);

    /**
     * 查询图书详情，待审核与拒绝状态仅所有者和管理员可见。
     *
     * @param id 图书主键
     * @return 详情视图
     */
    BookDetailVO detail(Long id);

    /**
     * 发布图书，初始状态为待审核。
     *
     * @param dto     图书表单
     * @param ownerId 所有者主键
     */
    void publish(BookSaveDTO dto, Long ownerId);

    /**
     * 编辑图书，关键字段变更后重新进入待审核。
     *
     * @param dto    图书表单
     * @param userId 当前用户主键
     */
    void update(BookSaveDTO dto, Long userId);

    /**
     * 审核图书：通过置为可借，拒绝置为审核拒绝并记录原因。
     *
     * @param bookId 图书主键
     * @param pass   是否通过
     * @param remark 审核意见，拒绝时必填
     */
    void audit(Long bookId, boolean pass, String remark);

    /**
     * 下架图书，仅所有者或管理员可操作。
     *
     * @param bookId 图书主键
     * @param userId 当前用户主键
     */
    void offline(Long bookId, Long userId);

    /**
     * 逻辑删除图书，存在进行中的借阅记录时拒绝。
     *
     * @param bookId 图书主键
     * @param userId 当前用户主键
     */
    void delete(Long bookId, Long userId);

    /**
     * 按主键获取图书，不存在时抛业务异常。
     *
     * @param bookId 图书主键
     * @return 图书实体
     */
    Book requireBook(Long bookId);
}
