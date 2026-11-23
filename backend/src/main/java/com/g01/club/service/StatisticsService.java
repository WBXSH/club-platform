package com.g01.club.service;

import com.g01.club.dto.StatisticsQueryDTO;
import com.g01.club.vo.FundByClubVO;
import com.g01.club.vo.StatisticsOverviewVO;
import com.g01.club.vo.StatusDistributionVO;
import com.g01.club.vo.TrendVO;

import java.util.List;

public interface StatisticsService {

    StatisticsOverviewVO overview(StatisticsQueryDTO query);

    List<FundByClubVO> fundByClub(StatisticsQueryDTO query);

    List<TrendVO> trend(StatisticsQueryDTO query);

    List<StatusDistributionVO> statusDistribution(StatisticsQueryDTO query);
}
