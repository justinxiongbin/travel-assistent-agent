package com.yq.travel.api.model;

/**
 * 仅向本次已授权客户端返回经校验的高德应用链接。
 *
 * @param url 高德个人地图导入或导航链接
 */
public record TripMapLink(String url) {

    /**
     * 禁止调试摘要输出含临时凭据或经纬度的链接。
     *
     * @return 脱敏后的固定摘要
     */
    @Override
    public String toString() {
        return "TripMapLink[redacted]";
    }

}
