package com.yq.travel.entity.vo.system;

import com.yq.travel.framework.arch.contract.BaseVO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;

@Data
@EqualsAndHashCode(callSuper = true)
public class RoleVO extends BaseVO {

	@Serial
	private static final long serialVersionUID = 1L;

	private String name;

	private String code;

	private Integer sort;

	private Integer status;

	private Integer dataScope;

}