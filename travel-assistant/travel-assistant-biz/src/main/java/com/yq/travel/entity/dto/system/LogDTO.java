package com.yq.travel.entity.dto.system;


import com.yq.travel.framework.arch.contract.BaseDTO;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;

@Data
@EqualsAndHashCode(callSuper = true)
public class LogDTO extends BaseDTO {

	@Serial
	private static final long serialVersionUID = 1L;

//	@Schema(description="操作时间范围")
//	List<String> createAt;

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