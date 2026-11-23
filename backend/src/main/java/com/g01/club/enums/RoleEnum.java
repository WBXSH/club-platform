package com.g01.club.enums;

/**
 * 角色
 */
public enum RoleEnum {

    STUDENT("学生"),
    REVIEWER("审核员"),
    ADMIN("管理员");

    private final String label;

    RoleEnum(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static RoleEnum of(String code) {
        if (code == null) {
            return null;
        }
        for (RoleEnum r : values()) {
            if (r.name().equals(code)) {
                return r;
            }
        }
        return null;
    }
}
