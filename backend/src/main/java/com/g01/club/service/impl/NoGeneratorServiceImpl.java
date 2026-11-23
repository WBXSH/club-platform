package com.g01.club.service.impl;

import com.g01.club.mapper.ActivityMapper;
import com.g01.club.mapper.SettlementMapper;
import com.g01.club.service.NoGeneratorService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.function.Supplier;

/**
 * 业务单号生成：ACT / STL + yyyyMMdd + 4 位序号。
 *
 * <p>序号用 <b>Redis INCR</b> 生成，天然原子，并发下不会像 "select max(seq)+1" 那样多个请求取到同一个值。
 * Redis 不可用时回落到数据库取最大值 +1（此时仍有并发风险，由唯一索引与上层重试兜底）。
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class NoGeneratorServiceImpl implements NoGeneratorService {

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final String ACTIVITY_SEQ_KEY = "g01:seq:activity:";
    private static final String SETTLEMENT_SEQ_KEY = "g01:seq:settlement:";
    /** 单号只按天递增，key 保留 2 天足够，避免长期堆积 */
    private static final Duration SEQ_TTL = Duration.ofDays(2);

    private final ActivityMapper activityMapper;
    private final SettlementMapper settlementMapper;
    private final StringRedisTemplate redisTemplate;

    @Override
    public String nextActivityNo() {
        String day = LocalDate.now().format(DAY);
        return next("ACT", day, () -> activityMapper.selectMaxSeqByPrefix("ACT" + day));
    }

    @Override
    public String nextSettlementNo() {
        String day = LocalDate.now().format(DAY);
        return next("STL", day, () -> settlementMapper.selectMaxSeqByPrefix("STL" + day));
    }

    private String next(String bizPrefix, String day, Supplier<Integer> dbMaxSupplier) {
        String prefix = bizPrefix + day;
        String key = (bizPrefix.startsWith("ACT") ? ACTIVITY_SEQ_KEY : SETTLEMENT_SEQ_KEY) + day;
        try {
            Long seq = redisTemplate.opsForValue().increment(key);
            if (seq != null && seq == 1L) {
                // 当日首次取号：用库里已有的最大序号初始化，避免与历史/种子数据撞号
                Integer dbMax = dbMaxSupplier.get();
                long base = (dbMax == null ? 0 : dbMax) + 1L;
                if (base > 1L) {
                    redisTemplate.opsForValue().set(key, String.valueOf(base), SEQ_TTL);
                    seq = base;
                } else {
                    redisTemplate.expire(key, SEQ_TTL);
                }
            }
            if (seq != null && seq > 0) {
                return prefix + String.format("%04d", seq);
            }
        } catch (Exception ex) {
            log.warn("Redis 取号失败，回落数据库取号：{}", ex.getMessage());
        }
        Integer dbMax = dbMaxSupplier.get();
        return prefix + String.format("%04d", (dbMax == null ? 0 : dbMax) + 1);
    }
}
