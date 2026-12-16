package com.yq.travel.entity.domain.travel;

import com.yq.travel.framework.arch.contract.BaseDO;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("TravelKnowledgeBaseDO")
public class TravelKnowledgeBaseDO extends BaseDO {

    private Long provinceId;

    private String provinceName;

    private String cityName;

    private Long districtId;

    private String name;

    private Integer status;

    private Integer documentCount;
    private Integer readyCount;
    private Integer processingCount;
    private Integer failedCount;

}
