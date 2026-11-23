package com.g01.club.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.g01.club.common.BusinessException;
import com.g01.club.entity.SysDict;
import com.g01.club.mapper.SysDictMapper;
import com.g01.club.service.DictService;
import com.g01.club.vo.DictVO;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 字典服务。
 *
 * <p>字典是"读多写少、几乎不变"的数据，而列表/详情页每次渲染都要取活动类别等标签，
 * 每次都查库属于浪费。这里加一层进程内缓存（5 分钟），不引入额外依赖：
 * 字典变更后最多 5 分钟自动生效；如需立即生效可调用 {@link #evictAll()}。
 */
@Service
public class DictServiceImpl implements DictService {

    private static final Duration CACHE_TTL = Duration.ofMinutes(5);
    private static final String ALL_KEY = "__ALL__";
    // 简单防击穿：按dictType加锁，避免同key并发查库
    private final ConcurrentHashMap<String, Object> lockMap = new ConcurrentHashMap<>();

    private final SysDictMapper dictMapper;
    private final Map<String, ListCacheEntry> cache = new ConcurrentHashMap<>();
    private volatile MapCacheEntry allCacheEntry;

    public DictServiceImpl(SysDictMapper dictMapper) {
        this.dictMapper = dictMapper;
    }

    @Override
    public List<DictVO> listByType(String dictType) {
        if (dictType == null || dictType.isBlank()) {
            throw BusinessException.notFound("字典类型不能为空");
        }
        ListCacheEntry entry = cache.get(dictType);
        if (entry != null && !entry.isExpired()) {
            return entry.data;
        }
        // 防击穿锁
        Object lock = lockMap.computeIfAbsent(dictType, k -> new Object());
        synchronized (lock) {
            // double check
            entry = cache.get(dictType);
            if (entry != null && !entry.isExpired()) {
                return entry.data;
            }
            List<SysDict> list = dictMapper.selectList(new LambdaQueryWrapper<SysDict>()
                    .eq(SysDict::getDictType, dictType)
                    .eq(SysDict::getStatus, 1)
                    .orderByAsc(SysDict::getSortNo));
            List<DictVO> result = new ArrayList<>(list.size());
            for (SysDict d : list) {
                result.add(new DictVO(d.getDictCode(), d.getDictLabel(), d.getSortNo()));
            }
            List<DictVO> immutable = List.copyOf(result);
            cache.put(dictType, new ListCacheEntry(immutable));
            return immutable;
        }
    }

    @Override
    public Map<String, List<DictVO>> listAll() {
        MapCacheEntry entry = allCacheEntry;
        if (entry != null && !entry.isExpired()) {
            return entry.data;
        }
        synchronized (this) {
            entry = allCacheEntry;
            if (entry != null && !entry.isExpired()) {
                return entry.data;
            }
            List<SysDict> list = dictMapper.selectList(new LambdaQueryWrapper<SysDict>()
                    .eq(SysDict::getStatus, 1)
                    .orderByAsc(SysDict::getDictType)
                    .orderByAsc(SysDict::getSortNo));
            Map<String, List<DictVO>> result = new LinkedHashMap<>();
            for (SysDict d : list) {
                result.computeIfAbsent(d.getDictType(), k -> new ArrayList<>())
                        .add(new DictVO(d.getDictCode(), d.getDictLabel(), d.getSortNo()));
            }
            // 内层List也转为不可变
            for (Map.Entry<String, List<DictVO>> e : result.entrySet()) {
                e.setValue(List.copyOf(e.getValue()));
            }
            Map<String, List<DictVO>> immutable = Collections.unmodifiableMap(result);
            allCacheEntry = new MapCacheEntry(immutable);
            return immutable;
        }
    }

    /** 字典维护后调用，立即失效本地缓存 */
    public void evictAll() {
        cache.clear();
        allCacheEntry = null;
        lockMap.clear();
    }

    private static final class ListCacheEntry {
        private final List<DictVO> data;
        private final long expireAt;
        ListCacheEntry(List<DictVO> data) {
            this.data = data;
            this.expireAt = System.currentTimeMillis() + CACHE_TTL.toMillis();
        }
        boolean isExpired() {
            return System.currentTimeMillis() > expireAt;
        }
    }

    private static final class MapCacheEntry {
        private final Map<String, List<DictVO>> data;
        private final long expireAt;
        MapCacheEntry(Map<String, List<DictVO>> data) {
            this.data = data;
            this.expireAt = System.currentTimeMillis() + CACHE_TTL.toMillis();
        }
        boolean isExpired() {
            return System.currentTimeMillis() > expireAt;
        }
    }
}

