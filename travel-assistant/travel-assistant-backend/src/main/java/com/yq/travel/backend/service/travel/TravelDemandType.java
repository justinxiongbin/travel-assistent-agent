package com.yq.travel.backend.service.travel;

import java.util.List;

/** 每个市级区划按这六个固定名称建库；类型名称保存在知识库 name 字段。 */
public final class TravelDemandType {
    public static final List<String> NAMES = List.of(
            "景点攻略", "美食攻略", "住宿攻略", "交通攻略", "行程攻略", "出行注意事项");

    private TravelDemandType() {
    }

    public static boolean supports(String name) {
        return name != null && NAMES.contains(name);
    }
}
