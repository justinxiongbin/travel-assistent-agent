package com.yq.travel.backend.service.travel.impl;

import com.yq.travel.backend.security.util.SecurityUtils;
import com.yq.travel.backend.service.travel.TravelOverviewService;
import com.yq.travel.dao.travel.TravelOverviewDAO;
import com.yq.travel.entity.domain.travel.TravelConversationSummaryDO;
import com.yq.travel.entity.domain.travel.TravelTripSummaryDO;
import com.yq.travel.entity.domain.travel.TravelUserSummaryDO;
import com.yq.travel.entity.query.travel.TravelOverviewQuery;
import com.yq.travel.framework.arch.contract.PagedResponse;
import com.yq.travel.framework.arch.contract.Pagination;
import com.yq.travel.framework.arch.contract.ResultCode;
import com.yq.travel.framework.exception.BusinessException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
public class TravelOverviewServiceImpl implements TravelOverviewService {
    private static final Set<String> TRIP_STATUSES = Set.of("UNDATED", "UPCOMING", "ACTIVE", "FINISHED");
    private final TravelOverviewDAO overviewDAO;

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<TravelUserSummaryDO> listUsers(TravelOverviewQuery query) {
        if (query.getStatus() != null && query.getStatus() != 0 && query.getStatus() != 1) {
            throw new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR, "账号状态不正确");
        }
        return page(query, overviewDAO.countUsers(query), overviewDAO::listUsers);
    }

    @Override
    public void updateUserStatus(Long id, int status) {
        Long actorId = SecurityUtils.getUserId();
        if (actorId == null || actorId <= 0) {
            throw new BusinessException(ResultCode.ACCESS_UNAUTHORIZED, "无法确认后台操作人");
        }
        if (id == null || id <= 0 || (status != 0 && status != 1)) {
            throw new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR, "游客编号或账号状态不正确");
        }
        if (overviewDAO.updateUserStatus(id, status, actorId) != 1) {
            throw new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR, "账号已删除或状态已变化，请刷新列表");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<TravelConversationSummaryDO> listConversations(TravelOverviewQuery query) {
        return page(query, overviewDAO.countConversations(query), overviewDAO::listConversations);
    }

    @Override
    @Transactional(readOnly = true)
    public PagedResponse<TravelTripSummaryDO> listTrips(TravelOverviewQuery query) {
        if (query.getTripStatus() != null && !TRIP_STATUSES.contains(query.getTripStatus())) {
            throw new BusinessException(ResultCode.USER_REQUEST_PARAMETER_ERROR, "行程状态不正确");
        }
        return page(query, overviewDAO.countTrips(query), overviewDAO::listTrips);
    }

    private <T> PagedResponse<T> page(TravelOverviewQuery query, int total,
                                      Function<TravelOverviewQuery, List<T>> loadRows) {
        List<T> rows = query.getStartRow() < total ? loadRows.apply(query) : List.of();
        return PagedResponse.writeSuccess(rows, new Pagination(total, query));
    }
}
