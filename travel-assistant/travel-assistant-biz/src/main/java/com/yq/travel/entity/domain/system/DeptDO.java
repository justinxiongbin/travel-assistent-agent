package com.yq.travel.entity.domain.system;

import com.yq.travel.framework.arch.contract.BaseDO;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("DeptDO")
public class DeptDO extends BaseDO {

	private String name;

	private String code;

	private Long parentId;

	private String treePath;

	private Integer sort;

	private Integer status;


}