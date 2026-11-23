package com.g01.club.service;

import com.g01.club.common.PageResult;
import com.g01.club.dto.AdminCreateDTO;
import com.g01.club.dto.UserAuditDTO;
import com.g01.club.vo.OptionVO;
import com.g01.club.vo.UserVO;

import java.util.List;

public interface UserService {

    PageResult<UserVO> page(String keyword, String role, Integer status, long pageNum, long pageSize);

    UserVO detail(Long id);

    void updateStatus(Long id, Integer status);

    List<OptionVO> options(String role);

    /** 待审核的审核员注册申请（status=2） */
    List<UserVO> pendingReviewers();

    /** 审核审核员注册申请：APPROVE -> 启用；REJECT -> 禁用（保留记录，用户名不释放） */
    void auditReviewer(Long id, UserAuditDTO dto);

    /** 新增管理员：仅已登录的管理员可调用 */
    UserVO createAdmin(AdminCreateDTO dto);
}
