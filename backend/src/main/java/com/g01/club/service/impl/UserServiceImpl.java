package com.g01.club.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.g01.club.common.BusinessException;
import com.g01.club.common.PageResult;
import com.g01.club.dto.AdminCreateDTO;
import com.g01.club.dto.UserAuditDTO;
import com.g01.club.entity.Club;
import com.g01.club.entity.SysUser;
import com.g01.club.enums.ActionEnum;
import com.g01.club.enums.RoleEnum;
import com.g01.club.enums.UserStatus;
import com.g01.club.mapper.ClubMapper;
import com.g01.club.mapper.SysUserMapper;
import com.g01.club.security.UserContext;
import com.g01.club.service.OperationLogService;
import com.g01.club.service.UserService;
import com.g01.club.vo.OptionVO;
import com.g01.club.vo.UserVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final SysUserMapper userMapper;
    private final ClubMapper clubMapper;
    private final UserRegistrar userRegistrar;
    private final OperationLogService logService;

    @Override
    public PageResult<UserVO> page(String keyword, String role, Integer status, long pageNum, long pageSize) {
        long safeSize = Math.min(Math.max(pageSize, 1), 100);
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .and(keyword != null && !keyword.isBlank(), w -> w
                        .like(SysUser::getUsername, keyword)
                        .or().like(SysUser::getRealName, keyword)
                        .or().like(SysUser::getStudentNo, keyword))
                .eq(role != null && !role.isBlank(), SysUser::getRole, role)
                .eq(status != null, SysUser::getStatus, status)
                .orderByAsc(SysUser::getId);
        Page<SysUser> page = userMapper.selectPage(new Page<>(Math.max(pageNum, 1), safeSize), wrapper);

        Map<Long, String> clubNames = clubNameMap();
        List<UserVO> records = page.getRecords().stream().map(u -> {
            UserVO vo = baseVO(u);
            vo.setClubName(u.getClubId() == null ? null : clubNames.get(u.getClubId()));
            return vo;
        }).toList();
        return new PageResult<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public UserVO detail(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw BusinessException.notFound("用户不存在");
        }
        UserVO vo = baseVO(user);
        if (user.getClubId() != null) {
            Club club = clubMapper.selectById(user.getClubId());
            vo.setClubName(club == null ? null : club.getName());
        }
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateStatus(Long id, Integer status) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw BusinessException.notFound("用户不存在");
        }
        if (user.getId().equals(UserContext.userId())) {
            throw BusinessException.paramError("不能禁用当前登录的管理员账号");
        }
        if (status != UserStatus.ACTIVE.getCode() && status != UserStatus.DISABLED.getCode()) {
            throw BusinessException.paramError("状态只能是 0（禁用）或 1（启用）");
        }
        // 条件更新：id + 查询出来的原始状态，防止覆盖（乐观锁）
        LambdaUpdateWrapper<SysUser> updateWrapper = new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .eq(SysUser::getStatus, user.getStatus())
                .set(SysUser::getStatus, status)
                .set(SysUser::getUpdatedAt, LocalDateTime.now());
        int affected = userMapper.update(null, updateWrapper);
        if (affected <= 0) {
            throw BusinessException.statusConflict("用户状态已被其他操作修改，请刷新重试");
        }
        log.info("用户状态变更 userId={} status={} operator={}", id, status, UserContext.userId());
    }

    @Override
    public List<OptionVO> options(String role) {
        LambdaQueryWrapper<SysUser> wrapper = new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getStatus, UserStatus.ACTIVE.getCode())
                .eq(role != null && !role.isBlank(), SysUser::getRole, role)
                .orderByAsc(SysUser::getId);
        List<SysUser> users = userMapper.selectList(wrapper);
        List<OptionVO> options = new ArrayList<>(users.size());
        for (SysUser user : users) {
            String extra = RoleEnum.of(user.getRole()) == null ? user.getRole()
                    : RoleEnum.of(user.getRole()).getLabel();
            options.add(new OptionVO(user.getId(), user.getRealName() + "(" + user.getUsername() + ")", extra));
        }
        return options;
    }

    @Override
    public List<UserVO> pendingReviewers() {
        List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getRole, RoleEnum.REVIEWER.name())
                .eq(SysUser::getStatus, UserStatus.PENDING.getCode())
                .orderByAsc(SysUser::getCreatedAt));
        Map<Long, String> clubNames = clubNameMap();
        List<UserVO> result = new ArrayList<>(users.size());
        for (SysUser user : users) {
            UserVO vo = baseVO(user);
            vo.setClubName(user.getClubId() == null ? null : clubNames.get(user.getClubId()));
            result.add(vo);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void auditReviewer(Long id, UserAuditDTO dto) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw BusinessException.notFound("用户不存在");
        }
        if (!RoleEnum.REVIEWER.name().equals(user.getRole())) {
            throw BusinessException.paramError("只能审核审核员注册申请");
        }
        if (user.getStatus() == null || user.getStatus() != UserStatus.PENDING.getCode()) {
            throw BusinessException.statusConflict("该申请已处理，请勿重复审核");
        }
        ActionEnum action = ActionEnum.of(dto.getAction());
        if (action == null) {
            throw BusinessException.paramError("action 只能是 APPROVE 或 REJECT");
        }
        boolean approve = action == ActionEnum.APPROVE;
        if (!approve && (dto.getComment() == null || dto.getComment().isBlank())) {
            throw BusinessException.paramError("驳回必须填写原因");
        }

        // 条件更新：id + PENDING，保证只能处理一次
        LambdaUpdateWrapper<SysUser> updateWrapper = new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .eq(SysUser::getStatus, UserStatus.PENDING.getCode())
                .set(SysUser::getStatus, approve ? UserStatus.ACTIVE.getCode() : UserStatus.DISABLED.getCode())
                .set(SysUser::getUpdatedAt, LocalDateTime.now());
        int affected = userMapper.update(null, updateWrapper);
        if (affected <= 0) {
            throw BusinessException.statusConflict("该申请已被其他人员审核，请刷新页面");
        }

        logService.logUser(id, UserStatus.PENDING.name(),
                approve ? UserStatus.ACTIVE.name() : UserStatus.DISABLED.name(),
                UserContext.userId(), UserContext.require().getRealName(),
                (approve ? "审核员注册申请通过" : "审核员注册申请驳回：" + dto.getComment()));
        log.info("审核员申请审批 userId={} action={} operator={}", id, action, UserContext.userId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserVO createAdmin(AdminCreateDTO dto) {
        if (!UserContext.isAdmin()) {
            throw BusinessException.forbidden("只有管理员可以创建管理员账号");
        }
        SysUser user = userRegistrar.create(dto.getUsername(), dto.getPassword(), dto.getRealName(),
                null, RoleEnum.ADMIN, null, dto.getPhone(), dto.getEmail(),
                UserStatus.ACTIVE.getCode());
        logService.logUser(user.getId(), null, UserStatus.ACTIVE.name(), UserContext.userId(),
                UserContext.require().getRealName(), "管理员创建管理员账号：" + dto.getUsername());
        return baseVO(user);
    }

    private Map<Long, String> clubNameMap() {
        return clubMapper.selectList(null).stream()
                .collect(Collectors.toMap(Club::getId, Club::getName, (a, b) -> a));
    }

    private UserVO baseVO(SysUser user) {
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
        return vo;
    }
}
