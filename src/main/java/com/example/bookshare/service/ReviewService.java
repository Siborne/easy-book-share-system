package com.example.bookshare.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.dto.MessageSaveDTO;
import com.example.bookshare.model.dto.ReviewSaveDTO;
import com.example.bookshare.model.vo.BookMessageVO;
import com.example.bookshare.model.vo.BookReviewVO;

/**
 * 书评与留言业务契约：发表、展示、修改、删除。
 */
public interface ReviewService {

    /**
     * 判断借阅记录当前是否可评价。
     *
     * @param recordId 借阅记录主键
     * @param userId   当前用户主键
     * @return 可评价返回 true
     */
    boolean canReview(Long recordId, Long userId);

    /**
     * 查询当前用户对某条借阅记录已发表的书评。
     *
     * @param recordId 借阅记录主键
     * @param userId   当前用户主键
     * @return 已评价返回书评视图，否则返回 null
     */
    BookReviewVO myReviewOf(Long recordId, Long userId);

    /**
     * 发表书评，借阅记录必须已完成且未评价。
     *
     * @param dto    书评表单
     * @param userId 当前用户主键
     */
    void add(ReviewSaveDTO dto, Long userId);

    /**
     * 本人 24 小时内修改书评。
     *
     * @param dto    书评表单
     * @param userId 当前用户主键
     */
    void update(ReviewSaveDTO dto, Long userId);

    /**
     * 本人删除自己的书评。
     *
     * @param reviewId 书评主键
     * @param userId   当前用户主键
     */
    void removeOwn(Long reviewId, Long userId);

    /**
     * 管理员软删除违规书评。
     *
     * @param reviewId 书评主键
     */
    void adminRemove(Long reviewId);

    /**
     * 分页查询某本书的公开书评。
     *
     * @param bookId 图书主键
     * @param page   页码
     * @param size   每页条数
     * @return 分页结果
     */
    IPage<BookReviewVO> pageByBook(Long bookId, int page, int size);

    /**
     * 图书平均分，无书评时返回 0。
     *
     * @param bookId 图书主键
     * @return 平均分
     */
    double averageOf(Long bookId);

    /**
     * 发表留言。
     *
     * @param dto    留言表单
     * @param userId 当前用户主键
     */
    void addMessage(MessageSaveDTO dto, Long userId);

    /**
     * 查询某本书的留言，按时间倒序。
     *
     * @param bookId 图书主键
     * @return 留言列表
     */
    java.util.List<BookMessageVO> messagesOf(Long bookId);

    /**
     * 后台分页查询书评。
     *
     * @param keyword 书名关键词
     * @param page    页码
     * @param size    每页条数
     * @return 分页结果
     */
    IPage<BookReviewVO> adminPage(String keyword, int page, int size);

    /**
     * 后台分页查询留言。
     *
     * @param keyword 书名关键词
     * @param page    页码
     * @param size    每页条数
     * @return 分页结果
     */
    IPage<BookMessageVO> adminMessagePage(String keyword, int page, int size);

    /**
     * 管理员隐藏或恢复书评。
     *
     * @param reviewId 书评主键
     * @param status   1 正常 0 隐藏
     */
    void changeStatus(Long reviewId, Integer status);

    /**
     * 管理员隐藏或恢复留言。
     *
     * @param messageId 留言主键
     * @param status    1 正常 0 隐藏
     */
    void changeMessageStatus(Long messageId, Integer status);

    /**
     * 管理员软删除违规留言。
     *
     * @param messageId 留言主键
     */
    void adminRemoveMessage(Long messageId);
}
