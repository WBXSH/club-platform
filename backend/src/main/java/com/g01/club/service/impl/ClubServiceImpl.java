package com.g01.club.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.g01.club.common.BusinessException;
import com.g01.club.common.PageResult;
import com.g01.club.dto.ClubSaveDTO;
import com.g01.club.entity.Activity;
import com.g01.club.entity.Club;
import com.g01.club.entity.SysUser;
import com.g01.club.enums.ActivityStatus;
import com.g01.club.mapper.ActivityMapper;
import com.g01.club.mapper.ClubMapper;
import com.g01.club.mapper.SysUserMapper;
import com.g01.club.security.UserContext;
import com.g01.club.service.ClubService;
import com.g01.club.vo.ClubVO;
import com.g01.club.vo.OptionVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class ClubServiceImpl implements ClubService {

    private final ClubMapper clubMapper;
    private final SysUserMapper userMapper;
    private final ActivityMapper activityMapper;
    private final RBloomFilter<String> clubCreateCachePenetrationBloomFilter;

    @Override
    public PageResult<ClubVO> page(String keyword, String category, Integer status, long pageNum, long pageSize) {
        long safeSize = Math.min(Math.max(pageSize, 1), 100);
        LambdaQueryWrapper<Club> wrapper = new LambdaQueryWrapper<Club>()
                .and(keyword != null && !keyword.isBlank(), w -> w.like(Club::getName, keyword)
                        .or().like(Club::getDescription, keyword))
                .eq(category != null && !category.isBlank(), Club::getCategory, category)
                .eq(status != null, Club::getStatus, status)
                .orderByAsc(Club::getId);
        Page<Club> page = clubMapper.selectPage(new Page<>(Math.max(pageNum, 1), safeSize), wrapper);

        Map<Long, Long> counts = activityCountMap();
        List<ClubVO> records = new ArrayList<>(page.getRecords().size());
        for (Club club : page.getRecords()) {
            records.add(toVO(club, counts.get(club.getId())));
        }
        return new PageResult<>(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public ClubVO detail(Long id) {
        Club club = clubMapper.selectById(id);
        if (club == null) {
            throw BusinessException.notFound("社团不存在");
        }
        return toVO(club, activityCountMap().get(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ClubVO create(ClubSaveDTO dto) {
        if (clubCreateCachePenetrationBloomFilter.contains(dto.getName())) {
            throw BusinessException.concurrent("社团名称已存在");
        }
        Club club = new Club();
        apply(dto, club);
        club.setBudgetUsed(BigDecimal.ZERO);
        club.setCreatedAt(LocalDateTime.now());
        club.setUpdatedAt(LocalDateTime.now());
        try {
            clubMapper.insert(club);
            clubCreateCachePenetrationBloomFilter.add(club.getName());
        } catch (DuplicateKeyException ex) {
            throw BusinessException.concurrent("社团名称已存在");
        }
        log.info("新增社团 id={} name={} operator={}", club.getId(), club.getName(), UserContext.userId());
        return toVO(club, 0L);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ClubVO update(Long id, ClubSaveDTO dto) {
        Club club = clubMapper.selectById(id);
        if (club == null) {
            throw BusinessException.notFound("社团不存在");
        }
        if (dto.getBudgetTotal().compareTo(club.getBudgetUsed()) < 0) {
            throw BusinessException.paramError("年度预算不能小于已占用预算 " + club.getBudgetUsed());
        }
        apply(dto, club);
        club.setUpdatedAt(LocalDateTime.now());
        try {
            clubMapper.updateById(club);
        } catch (DuplicateKeyException ex) {
            throw BusinessException.concurrent("社团名称已存在");
        }
        log.info("编辑社团 id={} operator={}", id, UserContext.userId());
        return toVO(club, activityCountMap().get(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Club club = clubMapper.selectById(id);
        if (club == null) {
            throw BusinessException.notFound("社团不存在");
        }
        long inFlight = activityMapper.selectCount(new LambdaQueryWrapper<Activity>()
                .eq(Activity::getClubId, id)
                .notIn(Activity::getStatus, ActivityStatus.SETTLED.name(), ActivityStatus.CANCELLED.name()));
        if (inFlight > 0) {
            throw BusinessException.statusConflict("该社团存在 " + inFlight + " 条在途活动单据，无法删除");
        }
        long users = userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getClubId, id));
        if (users > 0) {
            throw BusinessException.statusConflict("该社团下仍有 " + users + " 名成员，无法删除");
        }
        clubMapper.deleteById(id);
        log.info("删除社团 id={} operator={}", id, UserContext.userId());
    }

    @Override
    public List<OptionVO> options() {
        List<Club> clubs = clubMapper.selectList(new LambdaQueryWrapper<Club>()
                .eq(Club::getStatus, 1).orderByAsc(Club::getId));
        List<OptionVO> options = new ArrayList<>(clubs.size());
        for (Club club : clubs) {
            options.add(new OptionVO(club.getId(), club.getName(), club.getCategory()));
        }
        return options;
    }

    private void apply(ClubSaveDTO dto, Club club) {
        club.setName(dto.getName());
        club.setCategory(dto.getCategory());
        club.setLeaderUserId(dto.getLeaderUserId());
        club.setAdvisorUserId(dto.getAdvisorUserId());
        club.setBudgetTotal(dto.getBudgetTotal());
        club.setDescription(dto.getDescription());
        club.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
    }

    private Map<Long, Long> activityCountMap() {
        Map<Long, Long> map = new HashMap<>();
        for (Map<String, Object> row : activityMapper.countGroupByClub()) {
            Object id = row.get("clubId");
            Object cnt = row.get("cnt");
            if (id instanceof Number n && cnt instanceof Number c) {
                map.put(n.longValue(), c.longValue());
            }
        }
        return map;
    }

    private ClubVO toVO(Club club, Long activityCount) {
        ClubVO vo = new ClubVO();
        vo.setId(club.getId());
        vo.setName(club.getName());
        vo.setCategory(club.getCategory());
        vo.setLeaderUserId(club.getLeaderUserId());
        vo.setAdvisorUserId(club.getAdvisorUserId());
        vo.setBudgetTotal(club.getBudgetTotal());
        vo.setBudgetUsed(club.getBudgetUsed());
        vo.setBudgetRate(rate(club.getBudgetUsed(), club.getBudgetTotal()));
        vo.setDescription(club.getDescription());
        vo.setStatus(club.getStatus());
        vo.setCreatedAt(club.getCreatedAt());
        vo.setActivityCount(activityCount == null ? 0L : activityCount);
        if (club.getLeaderUserId() != null) {
            SysUser leader = userMapper.selectById(club.getLeaderUserId());
            vo.setLeaderName(leader == null ? null : leader.getRealName());
        }
        if (club.getAdvisorUserId() != null) {
            SysUser advisor = userMapper.selectById(club.getAdvisorUserId());
            vo.setAdvisorName(advisor == null ? null : advisor.getRealName());
        }
        return vo;
    }

    static BigDecimal rate(BigDecimal used, BigDecimal total) {
        if (used == null || total == null || total.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return used.multiply(BigDecimal.valueOf(100)).divide(total, 2, RoundingMode.HALF_UP);
    }
}
