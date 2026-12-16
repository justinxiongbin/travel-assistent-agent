package com.yq.travel.api.model;

import com.yq.travel.entity.dto.visitor.Principal;
import com.yq.travel.entity.dto.visitor.Workspace;

/**
 * 同一事务内取得的游客身份和工作区，仅供服务端处理本轮请求。
 *
 * @param principal 经令牌认证的游客身份及读取时的工作区版本
 * @param workspace 该版本对应的会话、行程和偏好快照
 */
public record WorkspaceContext(
        Principal principal,
        Workspace workspace) {

}
