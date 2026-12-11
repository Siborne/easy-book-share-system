package com.example.bookshare.service.impl;

import com.example.bookshare.mapper.ChartMapper;
import com.example.bookshare.model.vo.ChartItemVO;
import com.example.bookshare.service.ChartService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ChartServiceImpl implements ChartService {

    private final ChartMapper chartMapper;

    @Override
    public List<ChartItemVO> categoryDistribution() {
        return safe(chartMapper.selectCategoryDistribution());
    }

    @Override
    public List<ChartItemVO> monthlyTrend() {
        return safe(chartMapper.selectMonthlyTrend(6));
    }

    @Override
    public List<ChartItemVO> hotTop() {
        return safe(chartMapper.selectHotTop(10));
    }

    @Override
    public List<ChartItemVO> bookStatus() {
        return safe(chartMapper.selectBookStatus());
    }

    @Override
    public List<ChartItemVO> borrowStatus() {
        return safe(chartMapper.selectBorrowStatus());
    }

    @Override
    public java.util.Map<String, Long> overview() {
        java.util.Map<String, Long> result = chartMapper.selectOverview();
        return result == null ? java.util.Collections.emptyMap() : result;
    }

    private List<ChartItemVO> safe(List<ChartItemVO> list) {
        return list == null ? Collections.emptyList() : list;
    }
}
