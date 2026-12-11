package com.example.bookshare.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.bookshare.model.dto.BookQueryDTO;
import com.example.bookshare.model.entity.Book;
import com.example.bookshare.model.vo.BookDetailVO;
import com.example.bookshare.model.vo.BookListVO;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BookMapper extends BaseMapper<Book> {

    IPage<BookListVO> selectBookPage(IPage<BookListVO> page, @Param("q") BookQueryDTO q);

    BookDetailVO selectDetailById(@Param("id") Long id);

    /**
     * 按主键顺序返回已上架图书，供热门榜补全；顺序由调用方保证。
     *
     * @param ids 图书主键列表
     * @return 图书列表
     */
    List<BookListVO> selectHotByIds(@Param("ids") List<Long> ids);

    /**
     * 原子累加浏览量，供定时回写使用（T-1005）。
     *
     * @param bookId 图书主键
     * @param delta  增量，必须大于 0
     * @return 影响行数
     */
    int incrViewCount(@Param("bookId") Long bookId, @Param("delta") long delta);
}
