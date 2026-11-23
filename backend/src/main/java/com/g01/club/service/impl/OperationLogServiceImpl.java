package com.g01.club.service.impl;

import com.g01.club.entity.ApprovalRecord;
import com.g01.club.entity.StatusLog;
import com.g01.club.mapper.ApprovalRecordMapper;
import com.g01.club.mapper.StatusLogMapper;
import com.g01.club.security.LoginUser;
import com.g01.club.security.UserContext;
import com.g01.club.service.OperationLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class OperationLogServiceImpl implements OperationLogService {

    private final StatusLogMapper statusLogMapper;
    private final ApprovalRecordMapper approvalRecordMapper;

    @Override
    public void logActivity(Long activityId, String fromStatus, String toStatus, Long operatorId, String operatorName,
                            String remark) {
        log("ACTIVITY", activityId, fromStatus, toStatus, operatorId, operatorName, remark);
    }

    @Override
    public void logSettlement(Long settlementId, String fromStatus, String toStatus, Long operatorId,
                              String operatorName, String remark) {
        log("SETTLEMENT", settlementId, fromStatus, toStatus, operatorId, operatorName, remark);
    }

    @Override
    public void logUser(Long userId, String fromStatus, String toStatus, Long operatorId, String operatorName,
                        String remark) {
        log("USER", userId, fromStatus, toStatus, operatorId, operatorName, remark);
    }

    @Override
    public void record(Long activityId, String step, String action, String fromStatus, String toStatus,
                       String comment) {
        LoginUser user = UserContext.require();
        ApprovalRecord record = new ApprovalRecord();
        record.setActivityId(activityId);
        record.setStep(step);
        record.setHandlerId(user.getId());
        record.setAction(action);
        record.setFromStatus(fromStatus);
        record.setToStatus(toStatus);
        record.setComment(comment);
        record.setCreatedAt(LocalDateTime.now());
        approvalRecordMapper.insert(record);
    }

    private void log(String bizType, Long bizId, String from, String to, Long operatorId, String operatorName,
                     String remark) {
        StatusLog log = new StatusLog();
        log.setBizType(bizType);
        log.setBizId(bizId);
        log.setFromStatus(from);
        log.setToStatus(to);
        log.setOperatorId(operatorId);
        log.setOperatorName(operatorName);
        log.setRemark(remark);
        log.setCreatedAt(LocalDateTime.now());
        statusLogMapper.insert(log);
    }
}
