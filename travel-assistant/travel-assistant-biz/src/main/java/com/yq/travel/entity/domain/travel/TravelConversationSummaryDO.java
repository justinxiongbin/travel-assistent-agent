package com.yq.travel.entity.domain.travel;

import lombok.Data;
import org.apache.ibatis.type.Alias;

import java.time.LocalDateTime;

/** 会话运营统计，不包含游客身份、标题、正文或上下文。 */
@Data
@Alias("TravelConversationSummaryDO")
public class TravelConversationSummaryDO {
    private Long id;
    private Boolean hasTrip;
    private Integer questionCount;
    private Integer replyCount;
    private Integer stoppedCount;
    private Integer failureCount;
    private Integer faqHitCount;
    private Integer faqMissCount;
    private LocalDateTime updateAt;
}
