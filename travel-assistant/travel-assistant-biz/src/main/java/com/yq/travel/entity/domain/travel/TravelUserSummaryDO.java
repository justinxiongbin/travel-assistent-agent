package com.yq.travel.entity.domain.travel;

import lombok.Data;
import lombok.ToString;
import org.apache.ibatis.type.Alias;

import java.time.LocalDateTime;

/** 后台注册账号摘要。仅接收密码设置状态，不映射密码或哈希。 */
@Data
@ToString(onlyExplicitlyIncluded = true)
@Alias("TravelUserSummaryDO")
public class TravelUserSummaryDO {

    @ToString.Include
    private Long id;

    private String username;

    private String nickname;

    /** 小尺寸 JPEG，Jackson 按无前缀 Base64 返回；旧账号可为空。 */
    private byte[] avatar;

    private Boolean passwordSet;

    private Integer status;

    private LocalDateTime createAt;

    private LocalDateTime updateAt;

}
