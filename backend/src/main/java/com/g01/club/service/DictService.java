package com.g01.club.service;

import com.g01.club.vo.DictVO;

import java.util.List;
import java.util.Map;

public interface DictService {

    List<DictVO> listByType(String dictType);

    Map<String, List<DictVO>> listAll();
}
