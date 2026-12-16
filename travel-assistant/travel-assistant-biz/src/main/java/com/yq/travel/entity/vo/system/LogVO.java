package com.yq.travel.entity.vo.system;

import java.io.Serial;
import com.yq.travel.framework.arch.contract.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class LogVO extends BaseVO {

	@Serial
	private static final long serialVersionUID = 1L;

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

	@Schema(description = "操作人")
	private String operator;

	@Schema(description = "地区")
	private String region;

}