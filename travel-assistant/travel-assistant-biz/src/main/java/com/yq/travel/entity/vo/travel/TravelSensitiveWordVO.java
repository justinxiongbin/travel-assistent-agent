package com.yq.travel.entity.vo.travel;

import java.io.Serial;
import com.yq.travel.framework.arch.contract.BaseVO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import com.fasterxml.jackson.databind.annotation.JsonSerialize;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;

@Data
@EqualsAndHashCode(callSuper = true)
public class TravelSensitiveWordVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = 4745261987283067691L;

    private String word;

    private String remark;

    private Integer status;

    @Override
    @JsonSerialize(using = ToStringSerializer.class)
    public Long getId() {
        return super.getId();
    }

}
