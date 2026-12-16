package com.yq.travel.entity.dto.system;

import com.yq.travel.framework.arch.contract.BaseDTO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;

/**
 * 行政区域表 DTO
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class DistrictDTO extends BaseDTO {

    @Serial
    private static final long serialVersionUID = 3748291650234L;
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
