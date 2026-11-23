package com.g01.club.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.g01.club.dto.ActivityQueryDTO;
import com.g01.club.entity.Activity;
import com.g01.club.vo.ActivityVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;

@Mapper
public interface ActivityMapper extends BaseMapper<Activity> {

    /**
     * 多条件分页 + 联表 VO（申请单条 JOIN 社团/申请人/处理人，避免 N+1）
     */
    IPage<ActivityVO> selectActivityPage(IPage<ActivityVO> page,
                                         @Param("q") ActivityQueryDTO q,
                                         @Param("role") String role,
                                         @Param("userId") Long userId,
                                         @Param("userClubId") Long userClubId);

    ActivityVO selectActivityVoById(@Param("id") Long id);

    /**
     * 状态流转条件更新（乐观锁 + 状态前置条件）：
     * 影响行数为 0 说明状态已被他人改变或版本过期，调用方转 40901。
     */
    int casUpdateStatus(@Param("id") Long id,
                        @Param("fromStatus") String fromStatus,
                        @Param("toStatus") String toStatus,
                        @Param("fromVersion") Integer fromVersion,
                        @Param("approvedAmount") BigDecimal approvedAmount,
                        @Param("actualAmount") BigDecimal actualAmount,
                        @Param("handlerId") Long handlerId,
                        @Param("clearHandler") boolean clearHandler);

    /**
     * 单号日序号：ACT+yyyyMMdd+4 位
     */
    Integer selectMaxSeqByPrefix(@Param("prefix") String prefix);

    long countByStatus(@Param("status") String status, @Param("clubId") Long clubId);

    /**
     * 各社团活动数（一次聚合查完，避免逐个社团 COUNT 的 N+1）
     */
    @org.apache.ibatis.annotations.Select("SELECT club_id AS clubId, COUNT(*) AS cnt FROM activity "
            + "WHERE deleted = 0 GROUP BY club_id")
    java.util.List<java.util.Map<String, Object>> countGroupByClub();
}
