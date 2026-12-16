package com.yq.travel.entity.dto.travel;

import java.io.Serial;
import com.yq.travel.framework.arch.contract.BaseDTO;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class TravelKnowledgeBaseDTO extends BaseDTO {

    @Serial
    private static final long serialVersionUID = -9111482428152935254L;

    private Long provinceId;

    private Long districtId;

    private String name;

    private Integer status;

}
