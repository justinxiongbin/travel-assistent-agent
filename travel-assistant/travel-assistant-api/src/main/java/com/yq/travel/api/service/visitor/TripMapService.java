package com.yq.travel.api.service.visitor;

import com.yq.travel.api.model.TripMapLink;
import com.yq.travel.api.model.TripMapRequest;

/** 校验身份、行程归属和单次授权后，向高德申请应用链接。 */
public interface TripMapService {

    /**
     * 按已保存行程的天次和站点顺序生成个人地图导入链接。
     *
     * @param authorization 请求的 Bearer 登录凭据
     * @param remoteAddress 用于限流的连接来源地址
     * @param request 行程标识、修订号及本次授权
     * @return 已通过格式校验的个人地图链接
     */
    TripMapLink personal(String authorization, String remoteAddress, TripMapRequest request);

    /**
     * 使用指定站点的已保存坐标生成导航链接。
     *
     * @param authorization 请求的 Bearer 登录凭据
     * @param remoteAddress 用于限流的连接来源地址
     * @param request 行程标识、修订号、本次授权和站点索引
     * @return 已与目标站点坐标核对的导航链接
     */
    TripMapLink navigation(String authorization, String remoteAddress, TripMapRequest request);

}
