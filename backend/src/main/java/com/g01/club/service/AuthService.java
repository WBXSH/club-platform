package com.g01.club.service;

import com.g01.club.dto.LoginDTO;
import com.g01.club.dto.PasswordDTO;
import com.g01.club.dto.ProfileDTO;
import com.g01.club.dto.RegisterDTO;
import com.g01.club.dto.ReviewerRegisterDTO;
import com.g01.club.vo.LoginVO;
import com.g01.club.vo.UserVO;

public interface AuthService {

    LoginVO login(LoginDTO dto);

    /** 学生注册：注册后即可登录 */
    UserVO register(RegisterDTO dto);

    /** 审核员注册：注册后为「待审核」，需管理员审批通过才能登录 */
    UserVO registerReviewer(ReviewerRegisterDTO dto);

    UserVO me();

    UserVO updateProfile(ProfileDTO dto);

    void changePassword(PasswordDTO dto);

    void logout();
}
