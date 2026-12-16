package com.yq.travel.entity.vo.system;

import java.io.Serial;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import com.yq.travel.framework.arch.contract.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class UserVO extends BaseVO {

	@Serial
	private static final long serialVersionUID = 1L;

	private String username;

	private String nickname;

	private Integer gender;

	private Long deptId;

	@Schema(description = "用户头像")
	private String avatar;

	private String mobile;

	private Integer status;

	private String email;

	private String openid;

	@Schema(description = "企业微信链接")
	private String weworkUrl;

	@Schema(description="部门名称")
	private String deptName;

	@Schema(description="角色名称，多个使用英文逗号(,)分割")
	private String roleNames;

	@Schema(description="角色ID集合")
	private List<Long> roleIds;

	@Schema(description="累计提成")
	private BigDecimal totalCommission;

	@Schema(description="已提现提成")
	private BigDecimal withdrawnCommission;

	@Schema(description="待提现提成")
	private BigDecimal pendingCommission;

}