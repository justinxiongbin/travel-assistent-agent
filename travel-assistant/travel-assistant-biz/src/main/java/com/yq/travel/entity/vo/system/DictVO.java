package com.yq.travel.entity.vo.system;

import java.io.Serial;
import com.yq.travel.framework.arch.contract.BaseVO;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class DictVO extends BaseVO {

	@Serial
	private static final long serialVersionUID = 1L;

	private String dictCode;

	private String name;

	private Integer status;

	private String remark;

}