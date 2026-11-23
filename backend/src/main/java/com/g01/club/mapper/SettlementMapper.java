package com.g01.club.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.g01.club.dto.SettlementQueryDTO;
import com.g01.club.entity.Settlement;
import com.g01.club.vo.SettlementVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface SettlementMapper extends BaseMapper<Settlement> {

    IPage<SettlementVO> selectSettlementPage(IPage<SettlementVO> page,
                                             @Param("q") SettlementQueryDTO q,
                                             @Param("role") String role,
                                             @Param("userId") Long userId,
                                             @Param("userClubId") Long userClubId);

    SettlementVO selectSettlementVoById(@Param("id") Long id);

    SettlementVO selectByActivityId(@Param("activityId") Long activityId);

    Integer selectMaxSeqByPrefix(@Param("prefix") String prefix);

    /** 取实体（审批与重新提交时需要整行数据），activity_id 唯一索引保证最多一条 */
    @Select("SELECT * FROM settlement WHERE activity_id = #{activityId}")
    Settlement selectEntityByActivityId(@Param("activityId") Long activityId);

    /**
     * 统计某票据 URL 被多少结项单引用。
     * attachment_urls 是逗号分隔列表，URL 本身不含逗号，用 FIND_IN_SET 精确匹配；
     * 历史数据可能带空格，先去掉空格再比较。
     */
    @Select("SELECT COUNT(*) FROM settlement WHERE attachment_urls IS NOT NULL "
            + "AND FIND_IN_SET(#{url}, REPLACE(attachment_urls, ' ', '')) > 0")
    long countByAttachmentUrl(@Param("url") String url);

    /**
     * 审批条件更新：只允许把 PENDING 改成 PASS / REJECT。
     * 用 status 做 CAS，影响行数为 0 说明已被其他请求处理，调用方转 40901，
     * 避免"先查后改"的 TOCTOU 覆盖（无需给表加 version 列）。
     */
    @Update("UPDATE settlement SET status = #{status}, auditor_id = #{auditorId}, "
            + "audit_comment = #{comment}, audited_at = #{auditedAt} "
            + "WHERE id = #{id} AND status = 'PENDING'")
    int casAudit(@Param("id") Long id,
                 @Param("status") String status,
                 @Param("auditorId") Long auditorId,
                 @Param("comment") String comment,
                 @Param("auditedAt") LocalDateTime auditedAt);

    /**
     * 结项被驳回后重新提交：把 REJECT 的旧单原地恢复为 PENDING 并覆盖为最新材料。
     * 由于 settlement.activity_id 是唯一索引，不能插入第二条，只能复用原单。
     */
    @Update("UPDATE settlement SET actual_amount = #{actualAmount}, invoice_count = #{invoiceCount}, "
            + "summary = #{summary}, attachment_urls = #{attachmentUrls}, status = 'PENDING', "
            + "auditor_id = NULL, audit_comment = NULL, audited_at = NULL, submitted_at = #{submittedAt} "
            + "WHERE id = #{id} AND status = 'REJECT'")
    int resetRejectedToPending(@Param("id") Long id,
                               @Param("actualAmount") BigDecimal actualAmount,
                               @Param("invoiceCount") Integer invoiceCount,
                               @Param("summary") String summary,
                               @Param("attachmentUrls") String attachmentUrls,
                               @Param("submittedAt") LocalDateTime submittedAt);
}
