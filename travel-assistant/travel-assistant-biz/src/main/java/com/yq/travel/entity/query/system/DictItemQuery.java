package com.yq.travel.entity.query.system;

import java.util.List;

import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("DictItemQuery")
public class DictItemQuery extends BaseQuery {

	private String dictCode;

	private String value;

	private String label;

	private String tagType;

	private Integer status;

	private Integer sort;

	private String remark;

	private List<String> dictCodeList;
}