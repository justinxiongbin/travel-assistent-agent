package com.yq.travel.entity.dto.system;

import java.io.Serial;
import com.yq.travel.framework.arch.contract.BaseDTO;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class ConfigDTO extends BaseDTO {

	@Serial
	private static final long serialVersionUID = 1L;

	private String configName;

	private String configKey;

	private String configValue;

	private String remark;

}