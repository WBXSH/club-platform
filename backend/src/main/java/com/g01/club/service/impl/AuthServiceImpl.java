package com.g01.club.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.g01.club.common.BusinessException;
import com.g01.club.common.ResultCode;
import com.g01.club.dto.*;
import com.g01.club.entity.Activity;
import com.g01.club.entity.Club;
import com.g01.club.entity.SysUser;
import com.g01.club.enums.ActivityStatus;
import com.g01.club.enums.RoleEnum;
import com.g01.club.enums.UserStatus;
import com.g01.club.mapper.ActivityMapper;
import com.g01.club.mapper.ClubMapper;
import com.g01.club.mapper.SysUserMapper;
import com.g01.club.security.JwtUtil;
import com.g01.club.security.LoginUser;
import com.g01.club.security.TokenVersionStore;
import com.g01.club.security.UserContext;
import com.g01.club.service.AuthService;
import com.g01.club.vo.LoginVO;
import com.g01.club.vo.UserVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;


@Service
@Slf4j
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final SysUserMapper userMapper;
    private final ClubMapper clubMapper;
    private final ActivityMapper activityMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final TokenVersionStore tokenVersionStore;
    private final RBloomFilter<String> userRegisterCachePenetrationBloomFilter;
    private final UserRegistrar userRegistrar;

    @Override
    public LoginVO login(LoginDTO dto) {
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, dto.getUsername()));
        // 登录失败只记录用户名，不记录密码
        if (user == null || !passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            log.warn("登录失败 username={}", dto.getUsername());
            throw new BusinessException(ResultCode.UNAUTHORIZED, "用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            log.warn("登录失败（账号不可用） username={} status={}", dto.getUsername(), user.getStatus());
            if (user.getStatus() != null && user.getStatus() == UserStatus.PENDING.getCode()) {
                throw new BusinessException(ResultCode.FORBIDDEN, "账号待管理员审核，审核通过后才能登录");
            }
            throw new BusinessException(ResultCode.FORBIDDEN, "账号已被禁用，请联系管理员");
        }
        LoginUser loginUser = new LoginUser(user.getId(), user.getUsername(), user.getRealName(),
                user.getRole(), user.getClubId());
        // 把当前 token 版本写进 JWT：密码重置后版本提升，旧 token 会被拦截器拒绝
        loginUser.setTokenVersion(tokenVersionStore.current(user.getId()));
        String token = jwtUtil.generateToken(loginUser);
        log.info("登录成功 userId={} username={} role={}", user.getId(), user.getUsername(), user.getRole());

        LoginVO vo = new LoginVO();
        vo.setToken(token);
        vo.setExpiresIn(jwtUtil.getExpireHours() * 3600);
        vo.setUserInfo(toVO(user, true));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO register(RegisterDTO dto) {
        Club club = clubMapper.selectById(dto.getClubId());
        if (club == null || club.getStatus() == null || club.getStatus() != 1) {
            throw BusinessException.paramError("所属社团不存在或已停用");
        }
        SysUser user = userRegistrar.create(dto.getUsername(), dto.getPassword(), dto.getRealName(),
                dto.getStudentNo(), RoleEnum.STUDENT, dto.getClubId(), dto.getPhone(), dto.getEmail(),
                UserStatus.ACTIVE.getCode());
        return toVO(user, false);
    }

    /**
     * 审核员（指导老师）自助注册：注册后状态为「待审核」，必须由管理员审批通过才能登录。
     * 老师没有学号，studentNo 恒为 null（库中该列可空且唯一）。
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO registerReviewer(ReviewerRegisterDTO dto) {
        Club club = clubMapper.selectById(dto.getClubId());
        if (club == null || club.getStatus() == null || club.getStatus() != 1) {
            throw BusinessException.paramError("拟指导社团不存在或已停用");
        }
        SysUser user = userRegistrar.create(dto.getUsername(), dto.getPassword(), dto.getRealName(),
                null, RoleEnum.REVIEWER, dto.getClubId(), dto.getPhone(), dto.getEmail(),
                UserStatus.PENDING.getCode());
        log.info("审核员注册申请已提交，待管理员审核 userId={} username={}", user.getId(), user.getUsername());
        return toVO(user, false);
    }

    @Override
    public UserVO me() {
        hasUsername(UserContext.userName());
        SysUser user = userMapper.selectById(UserContext.userId());
        if (user == null) {
            throw BusinessException.notFound("用户不存在");
        }
        return toVO(user, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO updateProfile(ProfileDTO dto) {
        hasUsername(UserContext.userName());
        SysUser user = userMapper.selectById(UserContext.userId());
        if (user == null) {
            throw BusinessException.notFound("用户不存在");
        }
        if (!Objects.equals(user.getUsername(), UserContext.userName())) {
            throw BusinessException.concurrent("当前登录用户修改请求异常");
        }
        user.setRealName(dto.getRealName());
        user.setPhone(dto.getPhone());
        user.setEmail(dto.getEmail());
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
        // 姓名变了要同步刷新上下文里的展示名
        LoginUser current = UserContext.require();
        current.setRealName(dto.getRealName());
        return toVO(user, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changePassword(PasswordDTO dto) {
        hasUsername(UserContext.userName());
        SysUser user = userMapper.selectById(UserContext.userId());
        if (user == null) {
            throw BusinessException.notFound("用户不存在");
        }
        if (!Objects.equals(user.getUsername(), UserContext.userName())) {
            throw BusinessException.concurrent("当前登录用户修改请求异常");
        }
        if (!passwordEncoder.matches(dto.getOldPassword(), user.getPassword())) {
            throw BusinessException.paramError("原密码不正确");
        }
        if (dto.getOldPassword().equals(dto.getNewPassword())) {
            throw BusinessException.paramError("新密码不能与原密码相同");
        }
        user.setPassword(passwordEncoder.encode(dto.getNewPassword()));
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
        log.info("修改密码成功 userId={}", user.getId());
    }

    @Override
    public void logout() {
        LoginUser user = UserContext.get();
        if (user != null) {
            log.info("退出登录 userId={} username={}", user.getId(), user.getUsername());
        }
    }

    /**
     * 校验当前登录用户确实存在。
     * 布隆过滤器只做初筛：未命中时不直接判为不存在，回落查库，避免过滤器未预热或误判导致正常用户被拒。
     */
    private void hasUsername(String username) {
        if (userRegisterCachePenetrationBloomFilter.contains(username)) {
            return;
        }
        Long count = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, username));
        if (count == null || count == 0) {
            throw BusinessException.notFound("用户不存在");
        }
        // 查库命中说明过滤器漏了，补进去，后续请求走快速路径
        userRegisterCachePenetrationBloomFilter.add(username);
    }

    private UserVO toVO(SysUser user, boolean withStats) {
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRealName(user.getRealName());
        vo.setStudentNo(user.getStudentNo());
        vo.setRole(user.getRole());
        RoleEnum role = RoleEnum.of(user.getRole());
        vo.setRoleLabel(role == null ? user.getRole() : role.getLabel());
        vo.setClubId(user.getClubId());
        vo.setPhone(user.getPhone());
        vo.setEmail(user.getEmail());
        vo.setStatus(user.getStatus());
        vo.setStatusLabel(UserStatus.labelOf(user.getStatus()));
        vo.setCreatedAt(user.getCreatedAt());
        if (user.getClubId() != null) {
            Club club = clubMapper.selectById(user.getClubId());
            vo.setClubName(club == null ? null : club.getName());
        }
        if (withStats) {
            Long total = activityMapper.selectCount(new LambdaQueryWrapper<Activity>()
                    .eq(Activity::getApplicantId, user.getId()));
            Long settled = activityMapper.selectCount(new LambdaQueryWrapper<Activity>()
                    .eq(Activity::getApplicantId, user.getId())
                    .eq(Activity::getStatus, ActivityStatus.SETTLED.name()));
            vo.setMyActivityCount(total);
            vo.setMySettledCount(settled);
        }
        return vo;
    }
}
