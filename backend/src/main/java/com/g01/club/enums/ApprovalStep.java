package com.g01.club.enums;

/**
 * 审批步骤
 */
public enum ApprovalStep {

    REVIEW("审核"),
    FUND("经费审批"),
    SETTLE("结项审批");

    private final String label;

    ApprovalStep(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static String labelOf(String code) {
        for (ApprovalStep s : values()) {
            if (s.name().equals(code)) {
                return s.getLabel();
            }
        }
        return code;
    }
}
