package com.example.bookshare.mapper;

import com.example.bookshare.model.vo.ChartItemVO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 看板统计查询。全部走聚合 SQL，避免把明细拉进内存再统计。
 */
public interface ChartMapper {

    List<ChartItemVO> selectCategoryDistribution();

    List<ChartItemVO> selectMonthlyTrend(@Param("months") int months);

    List<ChartItemVO> selectHotTop(@Param("limit") int limit);

    List<ChartItemVO> selectBookStatus();

    List<ChartItemVO> selectBorrowStatus();
}
