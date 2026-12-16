package com.yq.travel.entity.domain.visitor;

import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.Alias;

/** 只在认证服务内部使用。不得直接返回到客户端，也不输出包含口令哈希的 toString。 */
@Getter
@Setter
@Alias("VisitorAccountDO")
public class VisitorAccountDO {
    private Long id;
    private String username;
    private String passwordHash;
    private String nickname;
    private byte[] avatar;
    private int status;
    private long sessionEpoch;
    private long workspaceVersion;
    private String activeChat;
    private boolean memoryEnabled;
}
