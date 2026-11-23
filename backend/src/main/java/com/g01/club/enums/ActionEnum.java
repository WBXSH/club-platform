package com.g01.club.enums;

/**
 * 审批动作
 */
public enum ActionEnum {

    APPROVE("通过"),
    REJECT("驳回");

    private final String label;

    ActionEnum(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static ActionEnum of(String code) {
        if (code == null) {
            return null;
        }
        for (ActionEnum a : values()) {
            if (a.name().equalsIgnoreCase(code)) {
                return a;
            }
        }
        return null;
    }
}
