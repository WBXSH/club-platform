package com.g01.club.dto;

import lombok.Data;

/**
 * 结项列表查询入参
 */
@Data
public class SettlementQueryDTO {

    private String keyword;
    private String status;
    private Long clubId;
    private String startDate;
    private String endDate;
    /** 只看我的 */
    private Boolean onlyMine = Boolean.FALSE;

    private long pageNum = 1;
    private long pageSize = 10;
}
