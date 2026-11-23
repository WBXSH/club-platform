package com.g01.club.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.g01.club.entity.ActivityItem;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface ActivityItemMapper extends BaseMapper<ActivityItem> {

    @Delete("DELETE FROM activity_item WHERE activity_id = #{activityId}")
    int deleteByActivityId(@Param("activityId") Long activityId);

    /**
     * 批量插入经费明细：一条 INSERT 写全部行，避免 N 条明细 N 次往返。
     * 明细数量由前端表单控制（通常 1~10 条），单条 SQL 不会被撑爆。
     */
    @Insert("<script>"
            + "INSERT INTO activity_item (activity_id, item_name, item_type, amount, remark) VALUES "
            + "<foreach collection='items' item='it' separator=','>"
            + "(#{it.activityId}, #{it.itemName}, #{it.itemType}, #{it.amount}, #{it.remark})"
            + "</foreach>"
            + "</script>")
    int insertBatch(@Param("items") List<ActivityItem> items);
}
