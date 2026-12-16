package com.yq.travel.entity.dto.system;

import com.yq.travel.framework.arch.contract.BaseDTO;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class UserRoleDTO extends BaseDTO {

	private static final long serialVersionUID = 1L;

	private Long userId;

	private Long roleId;

}