package com.yq.travel.backend.service.travel;

import com.yq.travel.entity.domain.travel.TravelConversationSummaryDO;
import com.yq.travel.entity.domain.travel.TravelTripSummaryDO;
import com.yq.travel.entity.domain.travel.TravelUserSummaryDO;
import com.yq.travel.entity.query.travel.TravelOverviewQuery;
import com.yq.travel.framework.arch.contract.PagedResponse;

public interface TravelOverviewService {
    PagedResponse<TravelUserSummaryDO> listUsers(TravelOverviewQuery query);

    void updateUserStatus(Long id, int status);

    PagedResponse<TravelConversationSummaryDO> listConversations(TravelOverviewQuery query);

    PagedResponse<TravelTripSummaryDO> listTrips(TravelOverviewQuery query);
}
