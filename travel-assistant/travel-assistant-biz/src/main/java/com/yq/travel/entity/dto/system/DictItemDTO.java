package com.yq.travel.entity.dto.system;

import java.io.Serial;
import com.yq.travel.framework.arch.contract.BaseDTO;

import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DictItemDTO extends BaseDTO {

	@Serial
	private static final long serialVersionUID = 1L;

	private String dictCode;

	private String value;

	private String label;

	private String tagType;

	private Integer status;

	private Integer sort;

	private String remark;

}