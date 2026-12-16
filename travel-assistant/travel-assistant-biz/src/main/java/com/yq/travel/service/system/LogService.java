package com.yq.travel.service.system;

import java.time.LocalDate;
import java.util.List;

import com.yq.travel.entity.vo.system.VisitStatsVO;
import com.yq.travel.entity.vo.system.VisitTrendVO;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Response;
import com.yq.travel.entity.query.system.LogQuery;
import com.yq.travel.entity.domain.system.LogDO;
import com.yq.travel.entity.dto.system.LogDTO;

public interface LogService {

	LogDO queryById(Long id);

	List<LogDO> queryList(LogQuery logQuery);

	PagedResponse<LogDO> queryForPage(LogQuery logQuery);

	Response<?> insert(LogDTO logDTO);

	Response<?> updateById(LogDTO logDTO);

	Response<?> deleteById(Long id);

    VisitTrendVO getVisitTrend(LocalDate start, LocalDate end);

	VisitStatsVO getVisitStats();
}
