package com.yq.travel.entity.query.system;

import com.yq.travel.framework.arch.contract.BaseQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;

/**
 * 行政区域表 Query
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Alias("DistrictQuery")
public class DistrictQuery extends BaseQuery {

    /**
     * 父级行政区划代码
     */
    private Long parentId;

    /**
     * 行政区划名称
     */
    private String name;

    /**
     * 层级：1-省级，2-地级，3-区县级
     */
    private Integer level;

}
