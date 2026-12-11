package com.example.bookshare.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.entity.MessageLog;

/**
 * 站内信业务契约：写入（含幂等）、分页、已读与未读数。
 */
public interface MessageService {

    /**
     * 写入一条站内信。相同 messageId 重复调用不产生新行。
     *
     * @param messageId 全局唯一消息 ID
     * @param userId    接收人主键
     * @param type      消息类型，见 {@link com.example.bookshare.common.enums.MessageType}
     * @param bizId     关联业务主键，可为空
     * @param title     标题
     * @param content   正文
     * @return 实际写入返回 true，命中幂等返回 false
     */
    boolean send(String messageId, Long userId, String type, Long bizId, String title, String content);

    /**
     * 分页查询本人站内信。
     *
     * @param userId 当前用户主键
     * @param page   页码，从 1 开始
     * @param size   每页条数
     * @param unread 为 true 时只查未读
     * @return 分页结果
     */
    IPage<MessageLog> page(Long userId, int page, int size, boolean unread);

    /**
     * 把本人的一条消息标记为已读。
     *
     * @param messageId 消息主键
     * @param userId    当前用户主键
     * @return 是否更新成功
     */
    boolean markRead(Long messageId, Long userId);

    /**
     * 把本人全部未读标记为已读。
     *
     * @param userId 当前用户主键
     * @return 更新行数
     */
    int markAllRead(Long userId);

    /**
     * 本人未读消息数，优先读 Redis 缓存。
     *
     * @param userId 当前用户主键
     * @return 未读数
     */
    long unreadCount(Long userId);
}
