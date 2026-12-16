package com.yq.travel.entity.dto.visitor;

import lombok.Builder;

/**
 * 登录和工作区共用的用户资料。
 *
 * @param id 用户标识
 * @param username 用户名
 * @param nickname 展示昵称
 * @param avatar 历史账号保留的 JPEG 缩略图 Base64 文本；无头像时为空
 */
@Builder(toBuilder = true)
public record UserProfile(String id, String username, String nickname, String avatar) {

    /**
     * 避免日志意外输出用户名、昵称或头像。
     *
     * @return 仅包含用户标识的摘要
     */
    @Override
    public String toString() {
        return "UserProfile[id=" + id + "]";
    }

}
