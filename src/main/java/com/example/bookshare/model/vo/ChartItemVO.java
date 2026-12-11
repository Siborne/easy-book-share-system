package com.example.bookshare.model.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 图表数据项：name/value 二元组，直接对应 ECharts 饼图与柱状图的数据结构。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChartItemVO {

    private String name;
    private Long value;
}
