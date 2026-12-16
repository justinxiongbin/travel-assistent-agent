package com.yq.travel.entity.domain.system;

import com.yq.travel.framework.arch.contract.BaseDO;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("DictItemDO")
public class DictItemDO extends BaseDO {

	private String dictCode;

	private String value;

	private String label;

	private String tagType;

	private Integer status;

	private Integer sort;

	private String remark;


}