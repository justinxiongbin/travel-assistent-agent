package com.yq.travel.entity.query.travel;

import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("TravelSensitiveWordQuery")
public class TravelSensitiveWordQuery extends BaseQuery {

    private String word;

    private Integer status;

}
