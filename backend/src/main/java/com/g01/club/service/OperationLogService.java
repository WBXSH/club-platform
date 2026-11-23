package com.g01.club.service;

/**
 * 状态日志与审批记录写入（与业务更新在同一事务内，保证留痕不丢）
 */
public interface OperationLogService {

    void logActivity(Long activityId, String fromStatus, String toStatus, Long operatorId, String operatorName,
                     String remark);

    void logSettlement(Long settlementId, String fromStatus, String toStatus, Long operatorId, String operatorName,
                       String remark);

    /** 账号状态留痕（如审核员注册申请的审批），biz_type = USER */
    void logUser(Long userId, String fromStatus, String toStatus, Long operatorId, String operatorName,
                 String remark);

    void record(Long activityId, String step, String action, String fromStatus, String toStatus, String comment);
}
