package com.yq.travel.api.model;

/**
 * 高德静态底图的中心点、缩放级别和图片尺寸。
 *
 * @param longitude GCJ-02 中心经度，范围为 -180 至 180 度
 * @param latitude GCJ-02 中心纬度，范围为 -85 至 85 度
 * @param zoom 缩放级别，范围为 3 至 17
 * @param width 图片宽度，范围为 128 至 900 像素
 * @param height 图片高度，范围为 128 至 900 像素
 */
public record StaticMapRequest(
        double longitude,
        double latitude,
        int zoom,
        int width,
        int height) {

}
