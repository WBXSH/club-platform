package com.g01.club.vo;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ActivityItemVO {

    private Long id;
    private String itemName;
    private String itemType;
    private String itemTypeLabel;
    private BigDecimal amount;
    private String remark;
}
