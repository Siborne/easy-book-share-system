package com.example.bookshare.service;

import com.example.bookshare.model.vo.ChartItemVO;

import java.util.List;

/**
 * 数据看板契约：5 组图表数据，全部按库实时统计（T-1007）。
 */
public interface ChartService {

    /** 分类占比：各分类已上架图书数。 */
    List<ChartItemVO> categoryDistribution();

    /** 月度趋势：近 6 个月发布量。 */
    List<ChartItemVO> monthlyTrend();

    /** 热门 Top10：按浏览量取已上架图书。 */
    List<ChartItemVO> hotTop();

    /** 图书状态分布。 */
    List<ChartItemVO> bookStatus();

    /** 借阅状态分布。 */
    List<ChartItemVO> borrowStatus();

    /** 首页概览数字：图书、待审核、可借、借出中、逾期、用户、公告。 */
    java.util.Map<String, Long> overview();
}
