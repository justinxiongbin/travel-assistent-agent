package com.yq.travel.entity.dto.system;

import com.yq.travel.framework.arch.contract.BaseDTO;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import org.apache.ibatis.type.Alias;

import java.io.Serial;

@Data
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
@AllArgsConstructor
public class RoleMenuDTO extends BaseDTO {

	@Serial
	private static final long serialVersionUID = 1L;

	private Long roleId;

	private Long menuId;

}