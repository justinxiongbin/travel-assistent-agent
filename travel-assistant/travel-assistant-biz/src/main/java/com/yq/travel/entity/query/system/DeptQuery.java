package com.yq.travel.entity.query.system;

import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("DeptQuery")
public class DeptQuery extends BaseQuery {

	private String name;

	private String code;

	private Long parentId;

	private String treePath;

	private Integer sort;

	private Integer status;



}