package com.yq.travel.entity.query.travel;

import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("TravelKnowledgeBaseQuery")
public class TravelKnowledgeBaseQuery extends BaseQuery {

    private Long provinceId;

    private Long districtId;

    private String name;

    private Integer status;

}
