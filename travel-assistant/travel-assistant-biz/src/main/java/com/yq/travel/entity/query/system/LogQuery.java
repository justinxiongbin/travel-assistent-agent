package com.yq.travel.entity.query.system;

import com.yq.travel.framework.arch.contract.BaseQuery;
import org.apache.ibatis.type.Alias;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Alias("LogQuery")
public class LogQuery extends BaseQuery {

	private String module;

	private String requestMethod;

	private String requestParams;

	private String responseContent;

	private String content;

	private String requestUri;

	private String method;

	private String ip;

	private String province;

	private String city;

	private Long executionTime;

	private String browser;

	private String browserVersion;

	private String os;


}