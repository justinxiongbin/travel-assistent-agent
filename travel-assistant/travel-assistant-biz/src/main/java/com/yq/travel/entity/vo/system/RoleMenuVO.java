package com.yq.travel.entity.vo.system;

import com.yq.travel.framework.arch.contract.BaseVO;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class RoleMenuVO extends BaseVO {

	private static final long serialVersionUID = 1L;

	private Long roleId;

	private Long menuId;

}