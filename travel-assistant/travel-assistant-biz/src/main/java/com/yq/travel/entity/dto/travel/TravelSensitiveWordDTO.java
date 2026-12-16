package com.yq.travel.entity.dto.travel;

import java.io.Serial;
import com.yq.travel.framework.arch.contract.BaseDTO;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class TravelSensitiveWordDTO extends BaseDTO {

    @Serial
    private static final long serialVersionUID = -8223649697052589420L;

    private String word;

    private String remark;

    private Integer status;

}
