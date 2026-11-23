package com.g01.club.dto;

import lombok.Data;

/**
 * 统计查询的"数据范围"参数（仅服务端填充，不参与请求参数绑定）
 */
@Data
public class StatScopeDTO {

    private String role;
    private Long userId;
    private Long userClubId;
    /** 管理员可按社团筛选 */
    private Long clubId;
    /** yyyy-MM-dd */
    private String startDate;
    /** yyyy-MM-dd */
    private String endDate;
    /** 趋势起始时间 yyyy-MM-dd */
    private String since;
}
