package com.yq.travel.entity.vo.system;

import com.yq.travel.framework.arch.contract.BaseVO;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;

@Data
@EqualsAndHashCode(callSuper = true)
public class DictItemVO extends BaseVO {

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