package com.yq.travel.entity.domain.system;

import com.yq.travel.framework.arch.contract.BaseDO;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.apache.ibatis.type.Alias;

/**
 * 行政区域表 DO
 */
@Data
@EqualsAndHashCode(callSuper = true)
@Alias("DistrictDO")
public class DistrictDO extends BaseDO {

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

    /**
     * 合并名称（省+市+区县）
     */
    private String mergerName;

    /**
     * 简称
     */
    private String shortName;

    /**
     * 拼音
     */
    private String pinyin;

    /**
     * 排序
     */
    private Integer sort;

}
