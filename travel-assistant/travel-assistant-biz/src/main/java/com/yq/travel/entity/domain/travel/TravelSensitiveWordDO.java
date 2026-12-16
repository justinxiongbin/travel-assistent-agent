package com.yq.travel.entity.domain.travel;

import com.yq.travel.framework.arch.contract.BaseDO;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("TravelSensitiveWordDO")
public class TravelSensitiveWordDO extends BaseDO {

    private String word;

    private String remark;

    private Integer status;

}
