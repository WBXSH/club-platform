package com.g01.club.security;

/**
 * 登录用户上下文对象（由拦截器从 JWT 还原，不落库）
 */
public class LoginUser {

    private Long id;
    private String username;
    private String realName;
    private String role;
    private Long clubId;
    /** token 版本号（JWT 的 tv 声明），密码重置后版本提升，旧 token 失效 */
    private Long tokenVersion;

    public LoginUser() {
    }

    public LoginUser(Long id, String username, String realName, String role, Long clubId) {
        this.id = id;
        this.username = username;
        this.realName = realName;
        this.role = role;
        this.clubId = clubId;
    }

    public boolean isAdmin() {
        return "ADMIN".equals(role);
    }

    public boolean isReviewer() {
        return "REVIEWER".equals(role);
    }

    public boolean isStudent() {
        return "STUDENT".equals(role);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getRealName() {
        return realName;
    }

    public void setRealName(String realName) {
        this.realName = realName;
    }

    public String getRole() {
        return role;
    }

    public void setRole(String role) {
        this.role = role;
    }

    public Long getClubId() {
        return clubId;
    }

    public void setClubId(Long clubId) {
        this.clubId = clubId;
    }

    public Long getTokenVersion() {
        return tokenVersion;
    }

    public void setTokenVersion(Long tokenVersion) {
        this.tokenVersion = tokenVersion;
    }
}
