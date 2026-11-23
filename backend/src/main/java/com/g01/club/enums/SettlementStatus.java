package com.g01.club.enums;

/**
 * 结项单状态
 */
public enum SettlementStatus {

    PENDING("待审批"),
    PASS("已通过"),
    REJECT("已驳回");

    private final String label;

    SettlementStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static String labelOf(String code) {
        for (SettlementStatus s : values()) {
            if (s.name().equals(code)) {
                return s.getLabel();
            }
        }
        return code;
    }
}
