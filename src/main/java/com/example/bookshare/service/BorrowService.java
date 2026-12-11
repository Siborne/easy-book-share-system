package com.example.bookshare.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.dto.BorrowApplyDTO;
import com.example.bookshare.model.dto.BorrowQueryDTO;
import com.example.bookshare.model.entity.BorrowRecord;
import com.example.bookshare.model.vo.BorrowListVO;

/**
 * 借阅与漂流业务契约：申请、审核、归还、漂流确认与监管。
 */
public interface BorrowService {

    /**
     * 提交借阅或漂流申请。10 秒内同一用户对同一图书重复提交被拒绝。
     *
     * @param dto     申请表单
     * @param userId  申请人主键
     * @param isAdmin 申请人是否管理员，管理员不允许发起申请（Q-05）
     * @return 新建记录主键
     */
    Long apply(BorrowApplyDTO dto, Long userId, boolean isAdmin);

    /**
     * 所有者审核申请。通过时借阅生成应还日期，漂流不生成。
     *
     * @param recordId 记录主键
     * @param pass     是否通过
     * @param remark   审核意见，拒绝时必填
     * @param userId   操作人主键，必须是图书所有者
     */
    void audit(Long recordId, boolean pass, String remark, Long userId);

    /**
     * 申请人取消自己的待审核申请。
     *
     * @param recordId 记录主键
     * @param userId   申请人主键
     */
    void cancel(Long recordId, Long userId);

    /**
     * 借阅者提交归还申请，状态 1/6 → 2，图书不释放。
     *
     * @param recordId 记录主键
     * @param userId   借阅者主键
     */
    void returnApply(Long recordId, Long userId);

    /**
     * 所有者确认归还，状态 2 → 3，图书恢复可借。
     *
     * @param recordId 记录主键
     * @param userId   所有者主键
     */
    void confirmReturn(Long recordId, Long userId);

    /**
     * 所有者驳回归还，状态 2 → 1，图书仍为已借出。
     *
     * @param recordId 记录主键
     * @param remark   驳回原因
     * @param userId   所有者主键
     */
    void rejectReturn(Long recordId, String remark, Long userId);

    /**
     * 漂流接收方确认收到，状态 1 → 3，图书恢复可借，不产生逾期。
     *
     * @param recordId 记录主键
     * @param userId   接收方主键
     */
    void confirmDrift(Long recordId, Long userId);

    /**
     * 管理员强制关闭异常记录并填写原因，图书恢复可借。
     *
     * @param recordId 记录主键
     * @param remark   关闭原因，必填
     */
    void forceClose(Long recordId, String remark);

    /**
     * 分页查询借阅记录，按 borrowQuery 指定的视角过滤。
     *
     * @param query 查询条件，ownerId 与 borrowerId 决定视角
     * @return 分页结果
     */
    IPage<BorrowListVO> page(BorrowQueryDTO query);

    /**
     * 按主键获取记录，不存在时抛业务异常。
     *
     * @param recordId 记录主键
     * @return 记录实体
     */
    BorrowRecord requireRecord(Long recordId);
}
