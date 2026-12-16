package com.yq.travel.entity.query.system;

import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("DictQuery")
public class DictQuery extends BaseQuery {

	private String dictCode;

	private String name;

	private Integer status;

	private String remark;


}