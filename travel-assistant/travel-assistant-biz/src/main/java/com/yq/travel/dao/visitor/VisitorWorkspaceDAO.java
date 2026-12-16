package com.yq.travel.dao.visitor;

import com.yq.travel.entity.domain.visitor.VisitorActivityDO;
import com.yq.travel.entity.domain.visitor.VisitorChargeDO;
import com.yq.travel.entity.domain.visitor.VisitorQuestionDO;
import com.yq.travel.entity.domain.visitor.VisitorTripDO;
import com.yq.travel.entity.domain.visitor.VisitorTurnDO;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface VisitorWorkspaceDAO {
    List<String> listTrips(@Param("userId") long userId);
    List<String> listPreferences(@Param("userId") long userId);
    List<VisitorTurnDO> listTurns(@Param("userId") long userId);
    List<String> listConversations(@Param("userId") long userId);

    int advanceVersion(@Param("userId") long userId, @Param("version") long version,
                       @Param("activeChat") String activeChat, @Param("enabled") boolean enabled);
    int retirePreferences(@Param("userId") long userId);
    int addPreferences(@Param("userId") long userId, @Param("values") List<String> values);

    Long findTrip(@Param("userId") long userId, @Param("publicId") String publicId);
    int insertTrip(@Param("userId") long userId, @Param("trip") VisitorTripDO trip);
    int updateTrip(@Param("userId") long userId, @Param("trip") VisitorTripDO trip,
                   @Param("revision") int revision);
    int deleteTrip(@Param("userId") long userId, @Param("publicId") String publicId);
    int removeCharges(@Param("tripId") long tripId);
    int addCharges(@Param("userId") long userId, @Param("tripId") long tripId,
                   @Param("items") List<VisitorChargeDO> items);
    int removeActivities(@Param("tripId") long tripId);
    int addActivities(@Param("userId") long userId, @Param("tripId") long tripId,
                      @Param("items") List<VisitorActivityDO> items);

    Long findConversation(@Param("userId") long userId, @Param("publicId") String publicId);
    int insertConversation(@Param("userId") long userId, @Param("publicId") String publicId,
                           @Param("title") String title, @Param("tripId") Long tripId, @Param("context") String context);
    int updateConversation(@Param("userId") long userId, @Param("publicId") String publicId,
                           @Param("title") String title, @Param("tripId") Long tripId, @Param("context") String context);
    int deleteConversation(@Param("userId") long userId, @Param("conversationId") long conversationId);

    int expireProposals(@Param("conversationId") long conversationId);
    int resolveProposal(@Param("conversationId") long conversationId, @Param("state") Integer state,
                        @Param("result") String result, @Param("content") String content);
    int insertQuestion(VisitorQuestionDO question);
    int insertReply(@Param("parent") VisitorQuestionDO parent, @Param("content") String content,
                    @Param("result") String result, @Param("revision") Integer revision,
                    @Param("proposal") String proposal);
}
