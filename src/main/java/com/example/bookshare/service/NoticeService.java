package com.example.bookshare.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.dto.NoticeQueryDTO;
import com.example.bookshare.model.dto.NoticeSaveDTO;
import com.example.bookshare.model.entity.Notice;

import java.util.List;

/**
 * 公告业务契约。
 */
public interface NoticeService {

    /**
     * 查询前台展示的最新公告，置顶优先。
     *
     * @param limit 最大条数
     * @return 公告列表
     */
    List<Notice> latest(int limit);

    /**
     * 后台分页查询公告，支持标题关键词与状态筛选。
     *
     * @param query 查询条件
     * @return 分页结果
     */
    IPage<Notice> page(NoticeQueryDTO query);

    /**
     * 查询前台公告详情，仅已发布公告可见。
     *
     * @param id 公告主键
     * @return 公告实体
     */
    Notice detail(Long id);

    /**
     * 新增或更新公告。
     *
     * @param dto     公告表单
     * @param adminId 操作管理员主键
     */
    void save(NoticeSaveDTO dto, Long adminId);

    /**
     * 逻辑删除公告。
     *
     * @param id 公告主键
     */
    void delete(Long id);

    /**
     * 上线或下线公告。
     *
     * @param id     公告主键
     * @param status 1 发布、0 下线
     */
    void changeStatus(Long id, Integer status);
}
