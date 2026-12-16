package com.yq.travel.entity.domain.travel;

import lombok.Data;
import org.apache.ibatis.type.Alias;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 保存行程的汇总信息，不包含游客身份、具体去向和出行日期。 */
@Data
@Alias("TravelTripSummaryDO")
public class TravelTripSummaryDO {
    private Long id;
    private String tripStatus;
    private Integer dayCount;
    private Integer travelerCount;
    private Integer activityCount;
    /** 仅含已知及估算项；无可核算项为 null，与免费区分。 */
    private BigDecimal totalEstimate;
    private Integer knownCount;
    private Integer estimatedCount;
    private Integer pendingCount;
    private Integer excludedCount;
    private LocalDateTime updateAt;
}
