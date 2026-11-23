package com.g01.club.enums;

/**
 * 活动状态（10 个）
 */
public enum ActivityStatus {

    DRAFT("草稿", false),
    PENDING_REVIEW("待审核", false),
    REVIEW_REJECTED("审核驳回", false),
    PENDING_FUND("待经费审批", false),
    FUND_REJECTED("经费超额驳回", false),
    APPROVED("已批准", false),
    IN_PROGRESS("执行中", false),
    PENDING_SETTLEMENT("待结项", false),
    SETTLED("已结项", true),
    CANCELLED("已取消", true);

    private final String label;
    private final boolean terminal;

    ActivityStatus(String label, boolean terminal) {
        this.label = label;
        this.terminal = terminal;
    }

    public String getLabel() {
        return label;
    }

    public boolean isTerminal() {
        return terminal;
    }

    public String code() {
        return name();
    }

    public static ActivityStatus of(String code) {
        if (code == null) {
            return null;
        }
        for (ActivityStatus s : values()) {
            if (s.name().equals(code)) {
                return s;
            }
        }
        return null;
    }

    public static String labelOf(String code) {
        ActivityStatus s = of(code);
        return s == null ? code : s.getLabel();
    }
}
