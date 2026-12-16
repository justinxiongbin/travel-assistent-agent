package com.yq.travel.api.model;

import org.springframework.http.MediaType;

/**
 * 可直接写入 HTTP 响应的静态底图，不包含上游请求地址或密钥。
 *
 * @param content 通过大小和文件头检查的图片字节
 * @param contentType 按文件头识别的 JPEG 或 PNG 媒体类型
 */
public record StaticMapResult(
        byte[] content,
        MediaType contentType) {

}
