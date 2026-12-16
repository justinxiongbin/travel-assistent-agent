package com.yq.travel.entity.dto.system;

import com.yq.travel.framework.arch.contract.BaseDTO;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DeptDTO extends BaseDTO {

	private static final long serialVersionUID = 1L;

	private String name;

	private String code;

	private Long parentId;

	private String treePath;

	private Integer sort;

	private Integer status;

	/** 机构ID（租户维度） */
}