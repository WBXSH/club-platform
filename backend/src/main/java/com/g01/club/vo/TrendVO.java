package com.g01.club.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class TrendVO {

    /** yyyy-MM */
    private String month;
    private Long activityCount;
    private BigDecimal actualAmount;
}
