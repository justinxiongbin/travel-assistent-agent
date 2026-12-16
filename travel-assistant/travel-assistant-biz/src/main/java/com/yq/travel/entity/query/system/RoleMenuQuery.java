package com.yq.travel.entity.query.system;

import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("RoleMenuQuery")
public class RoleMenuQuery extends BaseQuery {

	private Long roleId;

	private Long menuId;

}