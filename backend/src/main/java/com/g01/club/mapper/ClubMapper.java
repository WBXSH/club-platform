package com.g01.club.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.g01.club.entity.Club;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ClubMapper extends BaseMapper<Club> {

    /**
     * 占用预算（原子条件更新）：
     * WHERE 子句在存储引擎层完成"余额是否足够"的判断，避免先查后扣的 TOCTOU 超卖。
     * 返回 0 表示余额不足或社团不存在，调用方据此抛 42200。
     */
    @Update("UPDATE club SET budget_used = budget_used + #{amount} "
            + "WHERE id = #{clubId} AND budget_total - budget_used >= #{amount}")
    int increaseBudgetUsed(@Param("clubId") Long clubId, @Param("amount") java.math.BigDecimal amount);

    /**
     * 释放/回写预算：仅当结果不为负时更新，保证幂等安全。
     */
    @Update("UPDATE club SET budget_used = budget_used - #{amount} "
            + "WHERE id = #{clubId} AND budget_used >= #{amount}")
    int decreaseBudgetUsed(@Param("clubId") Long clubId, @Param("amount") java.math.BigDecimal amount);

    /**
     * 结项时按"批准金额 -> 实际金额"的差额释放预算（实际 <= 批准，差额非负）
     */
    @Update("UPDATE club SET budget_used = budget_used - #{amount} "
            + "WHERE id = #{clubId} AND budget_used >= #{amount}")
    int releaseBudget(@Param("clubId") Long clubId, @Param("amount") java.math.BigDecimal amount);
}
