package com.example.bookshare.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.bookshare.model.entity.BookCategory;

import java.util.List;

/**
 * 图书分类业务契约。
 */
public interface CategoryService {

    /**
     * 查询启用状态的分类，用于下拉与筛选。
     *
     * @return 按排序号升序的分类列表
     */
    List<BookCategory> listEnabled();

    /**
     * 分页查询分类。
     *
     * @param keyword 名称关键词，可为空
     * @param page    页码，从 1 开始
     * @param size    每页条数
     * @return 分页结果
     */
    IPage<BookCategory> page(String keyword, int page, int size);

    /**
     * 新增或更新分类，名称不可重复。
     *
     * @param category 分类实体，id 为空表示新增
     */
    void save(BookCategory category);

    /**
     * 删除分类，存在图书引用时拒绝。
     *
     * @param id 分类主键
     */
    void delete(Long id);
}
