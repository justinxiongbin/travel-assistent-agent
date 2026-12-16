package com.yq.travel.entity.query.system;

import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("UserQuery")
public class UserQuery extends BaseQuery {

	private String username;

	private String nickname;

	private Integer gender;

	private String password;

	private Long deptId;

	private String avatar;

	private String mobile;

	private Integer status;

	private String email;

	private String openid;

	/** 角色编码，用于筛选拥有特定角色的用户 */
	private String roleCode;

	/** 机构ID（租户/商户维度，用于数据隔离） */
}