package com.g01.club.dto;

import lombok.Data;

/**
 * 活动列表多条件查询入参（GET 查询参数绑定）
 */
@Data
public class ActivityQueryDTO {

    private String keyword;
    private String status;
    private Long clubId;
    private String category;
    /** yyyy-MM-dd */
    private String startDate;
    /** yyyy-MM-dd */
    private String endDate;
    /** 只看我的 */
    private Boolean onlyMine = Boolean.FALSE;
    /** 待办态过滤：逗号分隔多个状态 */
    private String statusList;

    private long pageNum = 1;
    private long pageSize = 10;
}
