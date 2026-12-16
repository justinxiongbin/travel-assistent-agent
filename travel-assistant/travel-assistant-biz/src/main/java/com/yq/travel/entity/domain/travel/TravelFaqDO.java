package com.yq.travel.entity.domain.travel;

import com.yq.travel.framework.arch.contract.BaseDO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("TravelFaqDO")
public class TravelFaqDO extends BaseDO {

    private String category;
    private String question;
    private String answer;
    private Integer status;
    private Integer indexRevision;
    private Integer indexState;
    private String failureReason;
}
