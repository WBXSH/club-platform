package com.g01.club.dto;

import lombok.Data;

/**
 * 统计筛选入参
 */
@Data
public class StatisticsQueryDTO {

    /** month / quarter / year / custom */
    private String range = "year";
    /** yyyy-MM-dd */
    private String startDate;
    /** yyyy-MM-dd */
    private String endDate;
    /** 管理员可按社团筛选 */
    private Long clubId;
}
