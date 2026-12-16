package com.yq.travel.api.controller.visitor;

import com.yq.travel.api.model.TripMapLink;
import com.yq.travel.api.model.TripMapRequest;
import com.yq.travel.api.service.visitor.TripMapService;
import com.yq.travel.framework.arch.contract.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 由用户主动触发的高德地图操作，不暴露给对话模型。 */
@Tag(name = "行程地图")
@RestController
@RequestMapping(value = "/api/v1/map", consumes = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class TripMapController {

    private final TripMapService tripMapService;

    /**
     * 为当前用户的已保存行程生成高德个人地图链接。
     *
     * @param authorization 登录凭据，包含 Bearer 前缀
     * @param mapRequest 行程引用及本次授权
     * @param request 用于获取限流来源地址的 HTTP 请求
     * @return 禁止缓存的个人地图链接
     */
    @Operation(summary = "将已保存行程导入高德个人地图")
    @PostMapping("/personal")
    public ResponseEntity<Result<TripMapLink>> personal(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody TripMapRequest mapRequest,
            HttpServletRequest request) {
        TripMapLink link = tripMapService.personal(authorization, request.getRemoteAddr(), mapRequest);
        // 链接本身包含一次导入所需的临时凭据，不允许中间代理保存。
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Result.success(link));
    }

    /**
     * 为当前用户的已保存行程中的一站生成高德导航链接。
     *
     * @param authorization 登录凭据，包含 Bearer 前缀
     * @param mapRequest 行程引用、站点索引及本次授权
     * @param request 用于获取限流来源地址的 HTTP 请求
     * @return 禁止缓存的单站导航链接
     */
    @Operation(summary = "导航到已保存行程的指定站点")
    @PostMapping("/navigation")
    public ResponseEntity<Result<TripMapLink>> navigation(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody TripMapRequest mapRequest,
            HttpServletRequest request) {
        TripMapLink link = tripMapService.navigation(authorization, request.getRemoteAddr(), mapRequest);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Result.success(link));
    }

}
