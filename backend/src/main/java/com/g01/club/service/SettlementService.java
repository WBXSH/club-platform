package com.g01.club.service;

import com.g01.club.common.PageResult;
import com.g01.club.dto.SettlementAuditDTO;
import com.g01.club.dto.SettlementQueryDTO;
import com.g01.club.vo.SettlementVO;

public interface SettlementService {

    PageResult<SettlementVO> page(SettlementQueryDTO query);

    SettlementVO detail(Long id);

    void audit(Long id, SettlementAuditDTO dto);
}
