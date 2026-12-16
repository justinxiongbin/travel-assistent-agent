package com.yq.travel.api.service.visitor.impl;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;

import com.yq.travel.api.model.StaticMapRequest;
import com.yq.travel.api.model.StaticMapResult;
import com.yq.travel.api.security.SignInLimiter;
import com.yq.travel.api.service.visitor.StaticMapService;
import com.yq.travel.entity.dto.visitor.Principal;
import com.yq.travel.framework.exception.VisitorException;
import com.yq.travel.service.visitor.VisitorAccountService;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 在服务端完成高德静态地图请求，客户端只接收图片，不接触高德密钥。 */
@Slf4j
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class StaticMapServiceImpl implements StaticMapService {

    private static final String STATIC_MAP_URL =
            "https://restapi.amap.com/v3/staticmap?location=%.6f,%.6f&zoom=%d&size=%d*%d&scale=1&key=%s";

    private final VisitorAccountService visitorAccountService;

    private final SignInLimiter signInLimiter;

    private final String amapWebKey;

    private final HttpClient httpClient;

    /**
     * 初始化静态地图服务，并创建连接超时为四秒的 HTTP 客户端。
     *
     * @param visitorAccountService 游客身份校验服务
     * @param signInLimiter 游客和连接来源共用的限流组件
     * @param amapWebKey 高德 Web 服务密钥，允许未配置时启动服务
     */
    @Autowired
    public StaticMapServiceImpl(
            VisitorAccountService visitorAccountService,
            SignInLimiter signInLimiter,
            @Value("${TRAVEL_ASSISTANT_AMAP_WEB_KEY:}") String amapWebKey) {
        this(visitorAccountService, signInLimiter, amapWebKey.strip(),
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build());
    }

    /**
     * 按游客和来源地址限制调用频率，仅对通过校验的请求访问地图服务。
     *
     * @param authorization 请求携带的游客身份令牌
     * @param remoteAddress 服务端取得的连接来源地址
     * @param staticMapRequest 地图中心点、缩放级别和图片尺寸
     * @return 可直接输出的地图图片及其实际媒体类型
     */
    @Override
    public StaticMapResult queryStaticMap(
            String authorization,
            String remoteAddress,
            StaticMapRequest staticMapRequest) {
        // 先验证身份，再检查参数和配置，避免向未认证请求暴露上游配置状态。
        Principal principal = visitorAccountService.identity(authorization, false);
        validateRange(staticMapRequest);
        if (amapWebKey.isEmpty()) {
            log.warn("静态地图请求被拒绝，阶段=检查服务配置，原因=静态地图服务尚未配置，错误类型=缺少配置");
            throw new VisitorException(503, "高德地图服务尚未配置");
        }
        // 两类限额分别计数，只有都通过才请求高德。
        signInLimiter.check("map:" + principal.id());
        signInLimiter.check("maps:" + remoteAddress);
        log.info("静态地图鉴权和限流校验通过，开始获取底图");
        return fetchImage(staticMapRequest);
    }

    /**
     * 拒绝无效坐标或超出允许范围的缩放级别、图片尺寸，不修改请求参数。
     *
     * @param staticMapRequest 待验证的静态地图请求
     * @throws VisitorException 参数不合法时抛出，HTTP 状态为 400
     */
    private static void validateRange(StaticMapRequest staticMapRequest) {
        double longitude = staticMapRequest.longitude();
        double latitude = staticMapRequest.latitude();
        int zoom = staticMapRequest.zoom();
        int width = staticMapRequest.width();
        int height = staticMapRequest.height();
        // NaN 不能通过普通大小比较排除，经纬度还需单独检查是否为有限数。
        if (!Double.isFinite(longitude) || Math.abs(longitude) > 180
                || !Double.isFinite(latitude) || Math.abs(latitude) > 85
                || zoom < 3 || zoom > 17 || width < 128 || width > 900 || height < 128 || height > 900) {
            throw new VisitorException(400, "地图范围无效");
        }
    }

    /**
     * 请求固定的高德静态地图地址，校验响应状态、大小和文件头。
     *
     * @param staticMapRequest 已完成范围检查的地图请求
     * @return 符合要求的 JPEG 或 PNG 图片
     * @throws VisitorException 上游不可用或未返回受支持的图片时抛出
     */
    private StaticMapResult fetchImage(StaticMapRequest staticMapRequest) {
        // 使用固定区域格式，避免系统语言设置改变坐标的小数点。
        String url = String.format(Locale.ROOT, STATIC_MAP_URL,
                staticMapRequest.longitude(), staticMapRequest.latitude(), staticMapRequest.zoom(),
                staticMapRequest.width(), staticMapRequest.height(),
                URLEncoder.encode(amapWebKey, StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .GET()
                .build();
        long started = System.nanoTime();
        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            byte[] content = response.body();
            long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
            // 即使上游状态为 200，也不能将 JSON 错误信息当作图片下发。
            String reason = response.statusCode() == 200 ? "图片大小超出允许范围" : "上游未返回成功状态";
            if (response.statusCode() == 200 && content.length > 8 && content.length <= 5_000_000) {
                MediaType type = null;
                if (content[0] == (byte) 0xff && content[1] == (byte) 0xd8) {
                    type = MediaType.IMAGE_JPEG;
                } else if (content[0] == (byte) 0x89 && content[1] == 'P' && content[2] == 'N' && content[3] == 'G') {
                    type = MediaType.IMAGE_PNG;
                }
                if (type != null) {
                    log.info("静态地图校验通过，图片类型={}，字节数={}，耗时{}ms", type, content.length, elapsed);
                    return new StaticMapResult(content, type);
                }
                reason = "文件头不是有效的 JPEG 或 PNG";
            }
            log.warn("静态地图获取失败，阶段=校验底图，原因={}，错误类型=上游响应无效，HTTP 状态={}，字节数={}，耗时{}ms",
                    reason, response.statusCode(), content.length, elapsed);
        } catch (InterruptedException ex) {
            // 恢复中断标志，保留调用线程的取消信号。
            Thread.currentThread().interrupt();
            log.warn("静态地图获取失败，阶段=请求底图，原因=调用线程被中断，错误类型={}，耗时{}ms",
                    ex.getClass().getSimpleName(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        } catch (IOException ex) {
            // 请求地址包含高德密钥，不能写入日志或错误响应。
            String reason = ex instanceof HttpTimeoutException ? "高德静态地图响应超时" : "高德静态地图连接或读写失败";
            log.warn("静态地图获取失败，阶段=请求底图，原因={}，错误类型={}，耗时{}ms",
                    reason, ex.getClass().getSimpleName(), TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started));
        }
        throw new VisitorException(502, "地图暂时无法加载，可查看行程时间轴。");
    }

}
