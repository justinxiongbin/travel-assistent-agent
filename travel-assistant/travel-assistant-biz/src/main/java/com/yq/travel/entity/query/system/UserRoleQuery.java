package com.yq.travel.entity.query.system;

import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.Set;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("UserRoleQuery")
public class UserRoleQuery extends BaseQuery {

	private Long userId;

	private Long roleId;

	private Set<Long> roleIdList;

	private Set<Long> userIdList;
}