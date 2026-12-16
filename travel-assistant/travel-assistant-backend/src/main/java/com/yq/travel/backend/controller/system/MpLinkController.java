package com.yq.travel.backend.controller.system;

import cn.binarywang.wx.miniapp.api.WxMaLinkService;
import cn.binarywang.wx.miniapp.api.WxMaQrcodeService;
import cn.binarywang.wx.miniapp.api.WxMaService;
import cn.binarywang.wx.miniapp.bean.urllink.GenerateUrlLinkRequest;
import com.yq.travel.framework.arch.contract.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.Base64;
import java.util.Map;

/**
 * 小程序链接/二维码生成
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@Tag(name = "05.小程序链接")
@RequestMapping("/api/v1/mp-link")
public class MpLinkController {

    private final WxMaService wxMaService;

    @Operation(summary = "生成小程序 URL Link（可发微信好友直接打开）")
    @PostMapping("/url-link")
    @PreAuthorize("@ss.hasPerm('system:mp-link:generate')")
    public Result<String> generateUrlLink(@RequestBody Map<String, String> params) {
        String path = params.getOrDefault("path", "pages/index/index");
        String query = params.getOrDefault("query", "");
        String env = params.getOrDefault("envVersion", "release");

        try {
            GenerateUrlLinkRequest request = new GenerateUrlLinkRequest();
            request.setPath(path);
            request.setQuery(query);
            request.setEnvVersion(env);

            String urlLink = wxMaService.getLinkService().generateUrlLink(request);
            log.info("生成URL Link成功: path={}, query={}, link={}", path, query, urlLink);
            return Result.success(urlLink);
        } catch (Exception e) {
            log.error("生成URL Link失败: path={}, query={}", path, query, e);
            return Result.failed("生成失败: " + e.getMessage());
        }
    }

    @Operation(summary = "生成小程序码（二维码图片）")
    @PostMapping("/qrcode")
    @PreAuthorize("@ss.hasPerm('system:mp-link:generate')")
    public Result<String> generateQrcode(@RequestBody Map<String, String> params) {
        String page = params.getOrDefault("page", "pages/index/index");
        String scene = params.getOrDefault("scene", "");
        int width = Integer.parseInt(params.getOrDefault("width", "430"));

        try {
            WxMaQrcodeService qrService = wxMaService.getQrcodeService();
            byte[] bytes = qrService.createWxaCodeUnlimitBytes(scene, page, false, "release", width, true, null, false);
            String base64 = Base64.getEncoder().encodeToString(bytes);
            return Result.success("data:image/png;base64," + base64);
        } catch (Exception e) {
            log.error("生成小程序码失败: page={}, scene={}", page, scene, e);
            return Result.failed("生成失败: " + e.getMessage());
        }
    }
}
