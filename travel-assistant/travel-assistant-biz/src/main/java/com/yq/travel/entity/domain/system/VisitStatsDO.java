package com.yq.travel.entity.domain.system;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import org.apache.ibatis.type.Alias;

import java.math.BigDecimal;

@Data
@Alias("VisitStatsDO")
public class VisitStatsDO {

    @Schema(description = "今日访问量 (PV)")
    private Integer todayCount;

    @Schema(description = "累计访问量 ")
    private Integer totalCount;

    @Schema(description = "页面访问量增长率")
    private BigDecimal growthRate;
}
