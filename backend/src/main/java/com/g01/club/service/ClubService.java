package com.g01.club.service;

import com.g01.club.common.PageResult;
import com.g01.club.dto.ClubSaveDTO;
import com.g01.club.vo.ClubVO;
import com.g01.club.vo.OptionVO;

import java.util.List;

public interface ClubService {

    PageResult<ClubVO> page(String keyword, String category, Integer status, long pageNum, long pageSize);

    ClubVO detail(Long id);

    ClubVO create(ClubSaveDTO dto);

    ClubVO update(Long id, ClubSaveDTO dto);

    void delete(Long id);

    List<OptionVO> options();
}
