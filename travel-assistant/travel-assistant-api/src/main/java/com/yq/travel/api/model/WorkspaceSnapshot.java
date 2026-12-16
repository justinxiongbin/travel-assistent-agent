package com.yq.travel.api.model;

import com.yq.travel.entity.dto.visitor.UserProfile;
import com.yq.travel.entity.dto.visitor.Workspace;

/**
 * 读取工作区或执行命令后返回客户端的最新快照。
 *
 * @param user 游客可见的账号资料
 * @param version 后续问答和工作区命令应携带的版本
 * @param workspace 当前游客的会话、行程和偏好
 */
public record WorkspaceSnapshot(
        UserProfile user,
        long version,
        Workspace workspace) {

}
