package com.yq.travel.api.service.visitor;

import com.yq.travel.api.model.StaticMapRequest;
import com.yq.travel.api.model.StaticMapResult;

/** 面向已认证游客的静态地图查询服务。 */
public interface StaticMapService {

    /**
     * 校验游客身份、地图参数和调用频率后，从固定的高德服务获取底图。
     *
     * @param authorization 请求携带的游客身份令牌，包含 Bearer 前缀
     * @param remoteAddress 服务端取得的连接来源地址，用于限制请求频率
     * @param staticMapRequest 地图中心点、缩放级别及图片尺寸
     * @return 已核验文件头和大小的图片及媒体类型
     */
    StaticMapResult queryStaticMap(
            String authorization,
            String remoteAddress,
            StaticMapRequest staticMapRequest);

}
