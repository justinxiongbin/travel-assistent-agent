package com.yq.travel.entity.domain.system;

import com.yq.travel.framework.arch.contract.BaseDO;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("DictDO")
public class DictDO extends BaseDO {

	private String dictCode;

	private String name;

	private Integer status;

	private String remark;


}