package com.yq.travel.api.controller.visitor;

import com.yq.travel.api.model.StaticMapRequest;
import com.yq.travel.api.model.StaticMapResult;
import com.yq.travel.api.service.visitor.StaticMapService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 为已认证的游客提供行程静态底图，客户端无需持有上游服务密钥。 */
@Tag(name = "行程地图")
@RestController
@RequestMapping("/api/v1/map")
@RequiredArgsConstructor
public class MapController {

    private final StaticMapService staticMapService;

    /**
     * 获取指定中心点和尺寸的静态底图，直接响应图片字节。
     *
     * @param authorization 游客的 Bearer 认证头
     * @param longitude 地图中心点的 GCJ-02 经度
     * @param latitude 地图中心点的 GCJ-02 纬度
     * @param zoom 地图缩放级别，范围为 3 至 17
     * @param width 图片宽度，范围为 128 至 900 像素
     * @param height 图片高度，范围为 128 至 900 像素
     * @param request 用于取得限流来源地址的 HTTP 请求
     * @return 禁止缓存的 PNG 或 JPEG 图片响应
     */
    @Operation(summary = "高德 GCJ-02 静态地图，scale=1")
    @GetMapping("/static")
    public ResponseEntity<byte[]> map(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestParam double longitude,
            @RequestParam double latitude,
            @RequestParam int zoom,
            @RequestParam int width,
            @RequestParam int height,
            HttpServletRequest request) {
        StaticMapRequest staticMapRequest = new StaticMapRequest(longitude, latitude, zoom, width, height);
        StaticMapResult staticMapResult = staticMapService.queryStaticMap(
                authorization, request.getRemoteAddr(), staticMapRequest);
        // 使用服务端从图片内容识别的类型，不直接透传上游响应头。
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(staticMapResult.contentType())
                .body(staticMapResult.content());
    }

}
