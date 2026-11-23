package com.g01.club.vo;

import lombok.Data;

@Data
public class LoginVO {

    private String token;
    private String tokenType = "Bearer";
    private long expiresIn;
    private UserVO userInfo;
}
