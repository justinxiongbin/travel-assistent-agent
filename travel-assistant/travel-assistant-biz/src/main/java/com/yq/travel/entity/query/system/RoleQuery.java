package com.yq.travel.entity.query.system;

import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("RoleQuery")
public class RoleQuery extends BaseQuery {

	private String name;

	private String code;

	private Integer sort;

	private Integer status;

	private Integer dataScope;

	private boolean isRoot =  false;

	private Long neId;

}