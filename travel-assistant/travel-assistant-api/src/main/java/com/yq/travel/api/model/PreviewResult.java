package com.yq.travel.api.model;

import com.yq.travel.entity.dto.visitor.Reply;

/**
 * 供客户端展示并按需确认的回答预览，尚未写入会话。
 *
 * @param previewId 服务端签发的短期标识，提交时还须核对所属游客和工作区版本
 * @param reply 本轮可展示的回答及业务卡片
 */
public record PreviewResult(
        String previewId,
        Reply reply) {

}
