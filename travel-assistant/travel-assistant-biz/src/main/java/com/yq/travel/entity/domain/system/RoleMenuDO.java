package com.yq.travel.entity.domain.system;

import com.yq.travel.framework.arch.contract.BaseDO;
import lombok.AllArgsConstructor;
import lombok.NoArgsConstructor;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("RoleMenuDO")
@AllArgsConstructor
@NoArgsConstructor
public class RoleMenuDO extends BaseDO {

	private Long roleId;

	private Long menuId;

}