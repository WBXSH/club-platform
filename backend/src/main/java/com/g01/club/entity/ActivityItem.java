package com.g01.club.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;

@Data
@TableName("activity_item")
public class ActivityItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long activityId;

    private String itemName;

    private String itemType;

    private BigDecimal amount;

    private String remark;
}
