package com.yq.travel.entity.domain.system;

import java.math.BigDecimal;
import com.yq.travel.framework.arch.contract.BaseDO;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("UserDO")
public class UserDO extends BaseDO {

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

	private BigDecimal totalCommission;

	private BigDecimal withdrawnCommission;

	private BigDecimal pendingCommission;

	/** 企业微信客服链接 */
	private String weworkUrl;

	/**
	 * 角色名称，多个使用英文逗号(,)分割
	 */
	private String roleNames;

	/**
	 * 部门名称
	 */
	private String deptName;

}