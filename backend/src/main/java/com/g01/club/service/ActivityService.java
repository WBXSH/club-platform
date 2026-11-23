package com.g01.club.service;

import com.g01.club.common.PageResult;
import com.g01.club.dto.ActivityQueryDTO;
import com.g01.club.dto.ActivitySaveDTO;
import com.g01.club.dto.CancelDTO;
import com.g01.club.dto.FinishDTO;
import com.g01.club.dto.FundApproveDTO;
import com.g01.club.dto.ReviewDTO;
import com.g01.club.vo.ActivityDetailVO;
import com.g01.club.vo.ActivityVO;
import com.g01.club.vo.ApprovalRecordVO;
import com.g01.club.vo.StatusLogVO;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

public interface ActivityService {

    PageResult<ActivityVO> page(ActivityQueryDTO query);

    ActivityDetailVO detail(Long id);

    ActivityVO create(ActivitySaveDTO dto);

    ActivityVO update(Long id, ActivitySaveDTO dto);

    void delete(Long id);

    /** 提交申请 / 重新提交（DRAFT、REVIEW_REJECTED、FUND_REJECTED 三个来源态） */
    void submit(Long id);

    void review(Long id, ReviewDTO dto);

    void fundApprove(Long id, FundApproveDTO dto);

    void start(Long id);

    void finish(Long id, FinishDTO dto);

    void cancel(Long id, CancelDTO dto);

    List<StatusLogVO> logs(Long id);

    List<ApprovalRecordVO> records(Long id);

    /** 流式导出 CSV：边查边写，避免大结果集在内存中拼接 */
    void exportCsv(ActivityQueryDTO query, OutputStream out) throws IOException;
}
