package com.example.bookshare.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.bookshare.common.BizException;
import com.example.bookshare.model.entity.Book;
import com.example.bookshare.model.entity.BookCategory;
import com.example.bookshare.mapper.BookCategoryMapper;
import com.example.bookshare.mapper.BookMapper;
import com.example.bookshare.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private final BookCategoryMapper categoryMapper;
    private final BookMapper bookMapper;

    /** 下拉只取启用分类（FR-BASE-02） */
    public List<BookCategory> listEnabled() {
        return categoryMapper.selectList(new LambdaQueryWrapper<BookCategory>()
                .eq(BookCategory::getStatus, 1)
                .orderByAsc(BookCategory::getSort)
                .orderByAsc(BookCategory::getId));
    }

    public IPage<BookCategory> page(String keyword, int page, int size) {
        LambdaQueryWrapper<BookCategory> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            wrapper.like(BookCategory::getName, keyword);
        }
        wrapper.orderByAsc(BookCategory::getSort).orderByAsc(BookCategory::getId);
        return categoryMapper.selectPage(new Page<>(page, Math.min(size, 100)), wrapper);
    }

    @Transactional(rollbackFor = Exception.class)
    public void save(BookCategory category) {
        if (!StringUtils.hasText(category.getName())) {
            throw new BizException("分类名称不能为空");
        }
        Long dup = categoryMapper.selectCount(new LambdaQueryWrapper<BookCategory>()
                .eq(BookCategory::getName, category.getName())
                .ne(category.getId() != null, BookCategory::getId, category.getId()));
        if (dup != null && dup > 0) {
            throw new BizException("分类名称已存在");
        }
        if (category.getSort() == null) {
            category.setSort(0);
        }
        if (category.getStatus() == null) {
            category.setStatus(1);
        }
        if (category.getId() == null) {
            categoryMapper.insert(category);
        } else {
            categoryMapper.updateById(category);
        }
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Long used = bookMapper.selectCount(new LambdaQueryWrapper<Book>()
                .eq(Book::getCategoryId, id));
        if (used != null && used > 0) {
            throw new BizException("该分类下还有图书，无法删除");
        }
        categoryMapper.deleteById(id);
    }
}
