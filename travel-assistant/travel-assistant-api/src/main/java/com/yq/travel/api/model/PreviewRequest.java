package com.yq.travel.api.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 普通问答和流式问答共用的回答预览请求，不表示用户已确认保存。
 *
 * @param version 客户端最近一次读取的工作区版本
 * @param question 游客本轮提出的问题
 * @param regenerate 是否要求重新生成回答
 * @param aiConsent 游客是否同意本轮使用联网智能问答
 */
public record PreviewRequest(
        @NotNull Long version,
        @NotBlank @Size(max = 500) String question,
        boolean regenerate,
        boolean aiConsent) {

}
