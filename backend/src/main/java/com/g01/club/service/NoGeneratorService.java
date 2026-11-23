package com.g01.club.service;

/**
 * 业务单号生成器：ACT/STL + yyyyMMdd + 4 位序号
 */
public interface NoGeneratorService {

    String nextActivityNo();

    String nextSettlementNo();
}
