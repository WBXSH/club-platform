package com.g01.club.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.g01.club.entity.SysUser;
import com.g01.club.mapper.SysUserMapper;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RBloomFilter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 注册布隆过滤器预热。
 *
 * <p>布隆过滤器只有"被 add 过"的用户名才一定命中。种子数据（seed.sql）与历史数据是直接写库的，
 * 不经过 register()，如果不预热，过滤器会对这些用户返回"不存在"，导致 /auth/me、修改资料等接口误判。
 *
 * <p>启动时把 sys_user 中已有的用户名全部灌进去；Redis 不可用时只告警不阻断启动
 * （业务侧 hasUsername() 还做了"未命中回落查库"的兜底）。
 */
@Slf4j
@Component
@Order(100)
public class BloomFilterWarmUpRunner implements ApplicationRunner {

    private static final int PAGE_SIZE = 500;

    private final SysUserMapper userMapper;
    private final RBloomFilter<String> userRegisterCachePenetrationBloomFilter;

    public BloomFilterWarmUpRunner(SysUserMapper userMapper,
                                   @Qualifier("userRegisterCachePenetrationBloomFilter")
                                   RBloomFilter<String> userRegisterCachePenetrationBloomFilter) {
        this.userMapper = userMapper;
        this.userRegisterCachePenetrationBloomFilter = userRegisterCachePenetrationBloomFilter;
    }

    @Override
    public void run(ApplicationArguments args) {
        long start = System.currentTimeMillis();
        int total = 0;
        long lastId = 0L;
        try {
            while (true) {
                List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                        .select(SysUser::getId, SysUser::getUsername)
                        .gt(SysUser::getId, lastId)
                        .orderByAsc(SysUser::getId)
                        .last("LIMIT " + PAGE_SIZE));
                if (users.isEmpty()) {
                    break;
                }
                for (SysUser user : users) {
                    // add 是幂等的，重复启动不会重复占用空间
                    userRegisterCachePenetrationBloomFilter.add(user.getUsername());
                    lastId = user.getId();
                    total++;
                }
                if (users.size() < PAGE_SIZE) {
                    break;
                }
            }
            log.info("注册布隆过滤器预热完成：{} 个用户名，耗时 {} ms", total, System.currentTimeMillis() - start);
        } catch (Exception ex) {
            // Redis 异常不应阻断应用启动，业务侧有查库兜底
            log.warn("注册布隆过滤器预热失败（不影响启动，将回落查库）：{}", ex.getMessage());
        }
    }
}
