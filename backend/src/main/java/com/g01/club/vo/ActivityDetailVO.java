package com.g01.club.vo;

import lombok.Data;

import java.util.List;

@Data
public class ActivityDetailVO {

    private ActivityVO activity;
    private List<ActivityItemVO> items;
    private List<ApprovalRecordVO> records;
    private List<StatusLogVO> logs;
    private SettlementVO settlement;
    /** 当前登录人可执行的动作，前端据此渲染按钮（后端仍会二次校验） */
    private List<String> actions;
}
