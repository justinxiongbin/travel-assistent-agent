package com.yq.travel.dao.travel;

import com.yq.travel.entity.domain.travel.TravelConversationSummaryDO;
import com.yq.travel.entity.domain.travel.TravelTripSummaryDO;
import com.yq.travel.entity.domain.travel.TravelUserSummaryDO;
import com.yq.travel.entity.query.travel.TravelOverviewQuery;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface TravelOverviewDAO {
    int countUsers(TravelOverviewQuery query);
    List<TravelUserSummaryDO> listUsers(TravelOverviewQuery query);
    int updateUserStatus(@Param("id") Long id, @Param("status") Integer status, @Param("actorId") Long actorId);

    int countConversations(TravelOverviewQuery query);
    List<TravelConversationSummaryDO> listConversations(TravelOverviewQuery query);

    int countTrips(TravelOverviewQuery query);
    List<TravelTripSummaryDO> listTrips(TravelOverviewQuery query);
}
