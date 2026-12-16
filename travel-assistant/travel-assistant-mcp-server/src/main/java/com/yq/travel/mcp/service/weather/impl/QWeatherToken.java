package com.yq.travel.mcp.service.weather.impl;

import lombok.extern.slf4j.Slf4j;
import org.jose4j.jws.AlgorithmIdentifiers;
import org.jose4j.jws.JsonWebSignature;
import org.jose4j.jwt.JwtClaims;
import org.jose4j.jwt.NumericDate;
import org.jose4j.lang.JoseException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.interfaces.EdECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.util.Arrays;
import java.util.Base64;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** 使用 jose4j 和 JDK 17 的 Ed25519 提供者签发和风天气短期令牌。 */
@Slf4j
final class QWeatherToken implements Supplier<String> {

    private static final Pattern PRIVATE_PEM = Pattern.compile(
            "\\s*-----BEGIN PRIVATE KEY-----\\s+([A-Za-z0-9+/=\\s]+)\\s+-----END PRIVATE KEY-----\\s*");

    private final QWeatherProperties properties;

    private final PrivateKey privateKey;

    private final Clock clock;

    private String token;

    private long refreshAt;

    /**
     * 只在启动时读取本地密钥，不在每次请求中读文件。
     *
     * @param properties 和风天气身份配置
     * @param clock UTC 时间源
     * @throws IOException 本机密钥不可读
     * @throws GeneralSecurityException 不是有效的 PKCS#8 Ed25519 私钥
     */
    QWeatherToken(QWeatherProperties properties, Clock clock) throws IOException, GeneralSecurityException {
        this.properties = properties;
        this.clock = clock;
        this.privateKey = readKey(Path.of(properties.privateKeyPath()));
    }

    /**
     * 读取限定大小的 PKCS#8 PEM，避免误将公钥或其他算法的私钥用于签名。
     *
     * @param path 私钥绝对路径
     * @return 已解析的 Ed25519 私钥
     * @throws IOException 文件不可读
     * @throws GeneralSecurityException 路径、PEM 或密钥算法不符合要求
     */
    private static PrivateKey readKey(Path path) throws IOException, GeneralSecurityException {
        if (!path.isAbsolute() || !Files.isRegularFile(path)) {
            throw new GeneralSecurityException("和风天气私钥必须为本地文件绝对路径");
        }
        byte[] pem;
        try (InputStream input = Files.newInputStream(path)) {
            pem = input.readNBytes(4097);
        }
        byte[] der = null;
        try {
            var matcher = PRIVATE_PEM.matcher(new String(pem, StandardCharsets.US_ASCII));
            if (pem.length > 4096 || !matcher.matches()) {
                throw new GeneralSecurityException("请使用 PKCS#8 PEM 格式的私钥");
            }
            der = Base64.getDecoder().decode(matcher.group(1).replaceAll("\\s", ""));
            PrivateKey key = KeyFactory.getInstance("Ed25519").generatePrivate(new PKCS8EncodedKeySpec(der));
            if (!(key instanceof EdECPrivateKey ed) || !"Ed25519".equals(ed.getParams().getName())) {
                throw new GeneralSecurityException("请使用 Ed25519 私钥");
            }
            return key;
        } finally {
            Arrays.fill(pem, (byte) 0);
            if (der != null) {
                Arrays.fill(der, (byte) 0);
            }
        }
    }

    /**
     * 并发请求共享有效令牌，过期前一分钟再签发，不写入磁盘或日志。
     *
     * @return 本次请求的 JWT，不含 Bearer 前缀
     * @throws IllegalStateException 签名失败
     */
    @Override
    public synchronized String get() {
        long now = clock.instant().getEpochSecond();
        if (token != null && now < refreshAt) {
            return token;
        }
        // 按和风文档回拨 30 秒以容忍轻微时钟偏差，仅写入必要的标准声明。
        long issuedAt = now - 30;
        long expiresAt = issuedAt + 900;
        JwtClaims claims = new JwtClaims();
        claims.setIssuer(properties.developerId());
        claims.setSubject(properties.projectId());
        claims.setIssuedAt(NumericDate.fromSeconds(issuedAt));
        claims.setExpirationTime(NumericDate.fromSeconds(expiresAt));
        JsonWebSignature signature = new JsonWebSignature();
        signature.setAlgorithmHeaderValue(AlgorithmIdentifiers.EDDSA);
        signature.setKeyIdHeaderValue(properties.keyId());
        signature.setPayload(claims.toJson());
        signature.setKey(privateKey);
        try {
            token = signature.getCompactSerialization();
            refreshAt = expiresAt - 60;
            log.info("和风天气 JWT 签发完成，有效期15分钟，提前1分钟刷新");
            return token;
        } catch (JoseException ex) {
            log.warn("和风天气 JWT 签名失败，请核对私钥类型，异常类型{}", ex.getClass().getSimpleName());
            throw new IllegalStateException("和风天气 JWT 签名失败", ex);
        }
    }

}
