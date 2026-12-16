package com.yq.travel.entity.dto.visitor;

import lombok.Builder;

/** 供鉴权与工作区版本校验使用，不包含口令或登录令牌。 */
@Builder(toBuilder = true)
public record Principal(long id, String name, String nickname, String avatar, long version, String current, boolean memory) {

    /**
     * 提取本人可见的账号资料，历史账号没有昵称时显示用户名。
     *
     * @return 用户资料，不含内部鉴权状态
     */
    public UserProfile profile() {
        return new UserProfile(Long.toString(id), name, nickname == null || nickname.isBlank() ? name : nickname, avatar);
    }

    /**
     * 避免日志输出个人资料和会话信息。
     *
     * @return 仅包含用户标识的摘要
     */
    @Override
    public String toString() {
        return "Principal[id=" + id + "]";
    }

}
