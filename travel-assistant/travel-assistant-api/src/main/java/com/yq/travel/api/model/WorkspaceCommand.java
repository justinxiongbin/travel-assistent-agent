package com.yq.travel.api.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;

import java.util.List;

/** 只接受命令参数，不接收工作区快照、用户 ID、金额或替换后的行程对象。 */
@Getter
@Setter
public class WorkspaceCommand {

    @NotNull
    private Long version;

    @NotBlank
    private String action;

    private String id;

    private String tripId;

    private String previewId;

    private String name;

    private String startDate;

    private String origin;

    private String returnPoint;

    private String stay;

    private Boolean accept;

    private Boolean enabled;

    @Size(max = 500)
    private List<String> preferences;

    // JSON 中“省略”与“显式传 null 清空”是两种不同的用户操作。
    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private boolean dateProvided;

    @JsonIgnore
    @Setter(AccessLevel.NONE)
    private int routeFields;

    /**
     * 设置出发日期，并记录请求是否显式包含日期字段。
     *
     * @param startDate 出发日期，显式传入 null 表示将日期改为待定
     */
    public void setStartDate(String startDate) {
        // 即使字段值为空也要标记为已提供，避免保存草稿时错误沿用旧日期。
        dateProvided = true;
        this.startDate = startDate;
    }

    /**
     * 设置出发地，并标记请求已提供出发地字段。
     *
     * @param origin 出发地，显式传入 null 表示清空
     */
    public void setOrigin(String origin) {
        // 三个路线字段分别占用一个标记位，写入顺序不影响完整性判断。
        routeFields |= 1;
        this.origin = origin;
    }

    /**
     * 设置返程地点，并标记请求已提供返程地点字段。
     *
     * @param returnPoint 返程地点，显式传入 null 表示清空
     */
    public void setReturnPoint(String returnPoint) {
        routeFields |= 2;
        this.returnPoint = returnPoint;
    }

    /**
     * 设置住宿区域，并标记请求已提供住宿区域字段。
     *
     * @param stay 住宿区域，显式传入 null 表示清空
     */
    public void setStay(String stay) {
        routeFields |= 4;
        this.stay = stay;
    }

    /**
     * 检查修改路线时是否明确提交了全部字段，防止遗漏的字段被误清空。
     *
     * @return 出发地、返程地点和住宿区域均已提供时返回 true
     */
    public boolean completeRoute() {
        // 校验的是字段是否出现，不是值是否非空。
        return routeFields == 7;
    }

}
