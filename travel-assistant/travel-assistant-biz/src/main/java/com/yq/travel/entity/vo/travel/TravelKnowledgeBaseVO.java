package com.yq.travel.entity.vo.travel;

import java.io.Serial;
import com.yq.travel.framework.arch.contract.BaseVO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

@Data
@EqualsAndHashCode(callSuper = true)
public class TravelKnowledgeBaseVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = 1019166753505423683L;

    @JsonSerialize(using = ToStringSerializer.class)
    private Long provinceId;

    private String provinceName;

    private String cityName;

    @JsonSerialize(using = ToStringSerializer.class)
    private Long districtId;

    private String name;

    private Integer status;

    private Integer documentCount;
    private Integer readyCount;
    private Integer processingCount;
    private Integer failedCount;

    @Override
    @JsonSerialize(using = ToStringSerializer.class)
    public Long getId() {
        return super.getId();
    }

}
