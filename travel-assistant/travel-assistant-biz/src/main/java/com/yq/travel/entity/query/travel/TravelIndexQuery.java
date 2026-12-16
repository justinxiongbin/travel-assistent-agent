package com.yq.travel.entity.query.travel;

import com.yq.travel.framework.arch.contract.BaseQuery;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.Alias;

import java.io.Serial;

@Getter
@Setter
@EqualsAndHashCode(callSuper = true)
@Alias("TravelIndexQuery")
public class TravelIndexQuery extends BaseQuery {

    @Serial
    private static final long serialVersionUID = 1L;

    private Integer status;
    private Integer indexState;
    private String category;
    private Long knowledgeBaseId;
}
