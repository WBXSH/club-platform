package com.g01.club.vo;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class UserVO {

    private Long id;
    private String username;
    private String realName;
    private String studentNo;
    private String role;
    private String roleLabel;
    private Long clubId;
    private String clubName;
    private String phone;
    private String email;
    private Integer status;
    /** 状态文案：已启用 / 已禁用 / 待审核 */
    private String statusLabel;
    private LocalDateTime createdAt;
    /** 个人中心统计：我提交的申请数 */
    private Long myActivityCount;
    /** 个人中心统计：已结项数 */
    private Long mySettledCount;
}
