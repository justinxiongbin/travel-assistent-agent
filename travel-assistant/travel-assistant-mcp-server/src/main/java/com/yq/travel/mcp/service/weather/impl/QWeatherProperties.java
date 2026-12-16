package com.yq.travel.mcp.service.weather.impl;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.util.regex.Pattern;

/**
 * 仅由天气 MCP 读取和风天气的 JWT 配置，工具参数不能覆盖配置。
 *
 * @param host 控制台分配的独立 API Host
 * @param developerId 开发者 ID，对应 iss
 * @param projectId 项目 ID，对应 sub
 * @param keyId 公钥凭据 ID，对应 kid
 * @param privateKeyPath 仓库外的 Ed25519 私钥文件路径
 */
@ConfigurationProperties("travel.mcp.qweather")
record QWeatherProperties(
        String host,
        String developerId,
        String projectId,
        String keyId,
        String privateKeyPath) {

    private static final Pattern HOST = Pattern.compile(
            "(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+qweatherapi\\.com");

    /**
     * 启动时不强制要求天气可用；配置不全时不读取私钥、不发起请求。
     *
     * @return 五项配置是否齐全
     */
    boolean configured() {
        return !host.isBlank() && !developerId.isBlank() && !projectId.isBlank()
                && !keyId.isBlank() && !privateKeyPath.isBlank();
    }

    /**
     * 只允许向官方独立域名发送 Bearer 令牌，拒绝路径、端口、查询参数及用户信息。
     *
     * @return 经过白名单验证的 HTTPS 地址
     * @throws IllegalArgumentException 域名不符合控制台 API Host 规范
     */
    URI endpoint() {
        if (host == null || host.length() > 253 || !HOST.matcher(host).matches()) {
            throw new IllegalArgumentException("请核对和风天气独立 API Host");
        }
        return URI.create("https://" + host);
    }

    /**
     * 避免框架或诊断日志打印开发者配置。
     *
     * @return 不包含任何配置值的类型标识
     */
    @Override
    public String toString() {
        return "QWeatherProperties[已脱敏]";
    }

}
