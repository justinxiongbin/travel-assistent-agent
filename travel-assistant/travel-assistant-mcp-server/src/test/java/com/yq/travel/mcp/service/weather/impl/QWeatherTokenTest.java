package com.yq.travel.mcp.service.weather.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PublicKey;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** 仅在测试临时目录创建一次性 Ed25519 密钥，使用 JDK 独立验签，不加载运行环境或发起网络请求。 */
class QWeatherTokenTest {

    private static final String HOST = "h2a9cf3mhs.xy.qweatherapi.com";

    private static final Instant START = Instant.parse("2026-12-15T00:00:00Z");

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @TempDir
    private Path directory;

    /**
     * 通过独立公钥验签，核对首次签发、有效期内复用、提前刷新以及长时间未访问后的重新签发。
     *
     * @throws GeneralSecurityException 无法生成测试密钥或验证签名
     * @throws IOException 临时文件读写失败
     */
    @Test
    void signsAndRefreshesShortLivedTokens() throws GeneralSecurityException, IOException {
        KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        Path file = directory.resolve("signing.pem");
        Files.writeString(file, pem(pair.getPrivate().getEncoded()), StandardCharsets.US_ASCII);
        Clock clock = mock(Clock.class);
        when(clock.instant()).thenReturn(START);
        QWeatherToken supplier = new QWeatherToken(properties(HOST, file), clock);

        String initial = supplier.get();
        verify(initial, pair.getPublic(), START);
        // Ed25519 对相同输入的签名确定，必须把时钟推进到下一分钟后再验证缓存复用。
        when(clock.instant()).thenReturn(START.plusSeconds(60));
        assertThat(supplier.get()).isEqualTo(initial);

        // iat 回拨 30 秒，900 秒有效期还剩 59 秒时就应重签，不等待上游拒绝。
        Instant refresh = START.plusSeconds(811);
        when(clock.instant()).thenReturn(refresh);
        verify(supplier.get(), pair.getPublic(), refresh);
        Instant later = refresh.plusSeconds(901);
        when(clock.instant()).thenReturn(later);
        verify(supplier.get(), pair.getPublic(), later);
    }

    /** 启动时配置不全应阻止外部调用，诊断字符串不能包含主机、账号标识或私钥路径。 */
    @Test
    void requiresAllCredentialsAndRedactsTheConfiguration() {
        Path file = directory.resolve("signing.pem");
        QWeatherProperties config = properties(HOST, file);
        assertThat(config.configured()).isTrue();
        assertThat(config.toString()).doesNotContain(HOST, config.developerId(), config.projectId(),
                config.keyId(), config.privateKeyPath());
        assertThat(properties(" ", file).configured()).isFalse();
        assertThat(new QWeatherProperties(HOST, " ", "project", "key", file.toString()).configured()).isFalse();
        assertThat(new QWeatherProperties(HOST, "developer", " ", "key", file.toString()).configured()).isFalse();
        assertThat(new QWeatherProperties(HOST, "developer", "project", " ", file.toString()).configured()).isFalse();
        assertThat(new QWeatherProperties(HOST, "developer", "project", "key", " ").configured()).isFalse();
    }

    /** 只允许和风天气专属主机名，由服务端固定 HTTPS，拒绝携带凭据、路径或非预期主机的配置。 */
    @Test
    void onlyAcceptsAPlainQWeatherHost() {
        Path file = directory.resolve("signing.pem");
        assertThat(properties(HOST, file).endpoint()).isEqualTo(URI.create("https://" + HOST));
        for (String invalid : List.of("127.0.0.1", "qweatherapi.com", "fakeqweatherapi.com", HOST + ".example.org",
                "example.org@" + HOST, "http://" + HOST, "https://" + HOST, HOST + ":443", HOST + "/path",
                HOST + "?a=1", HOST + "#test")) {
            assertThatThrownBy(() -> properties(invalid, file).endpoint()).isInstanceOf(IllegalArgumentException.class);
        }
    }

    /**
     * 破损的 PKCS#8、误填的公钥和缺少 PEM 头尾的裸数据都不允许用于签名。
     *
     * @throws IOException 临时文件写入失败
     * @throws GeneralSecurityException 无法生成测试密钥
     */
    @Test
    void rejectsInvalidOrMisplacedKeyMaterial() throws IOException, GeneralSecurityException {
        KeyPair pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        Path file = directory.resolve("invalid.pem");
        Clock clock = Clock.fixed(START, ZoneOffset.UTC);
        for (String invalid : List.of(pem(new byte[]{1, 2, 3}), pem(pair.getPublic().getEncoded()),
                Base64.getEncoder().encodeToString(pair.getPrivate().getEncoded()))) {
            Files.writeString(file, invalid, StandardCharsets.US_ASCII);
            assertThatThrownBy(() -> new QWeatherToken(properties(HOST, file), clock).get())
                    .isInstanceOf(GeneralSecurityException.class);
        }
        // 不能把相对路径理解为项目目录中的文件，也不应等到尝试读文件时才报告路径错误。
        Path relative = directory.getFileName().resolve("signing.pem");
        assertThatThrownBy(() -> new QWeatherToken(properties(HOST, relative), clock).get())
                .isInstanceOf(GeneralSecurityException.class);
    }

    /**
     * 构造独立的测试账号参数，三项标识故意使用不同值，避免串位也能通过断言。
     *
     * @param host 测试的 API Host
     * @param file 待验证的测试私钥路径
     * @return 仅用于离线验证的天气配置
     */
    private static QWeatherProperties properties(String host, Path file) {
        return new QWeatherProperties(host, "Q12345ABCD", "ABCDE23456", "ABCDE12345", file.toString());
    }

    /**
     * 将测试字节写成标准 PKCS#8 PEM 文本。
     *
     * @param bytes 本次用例生成的二进制内容
     * @return 带头尾的测试密钥文本
     */
    private static String pem(byte[] bytes) {
        return "-----BEGIN PRIVATE KEY-----\n" + Base64.getEncoder().encodeToString(bytes)
                + "\n-----END PRIVATE KEY-----\n";
    }

    /**
     * 对实际输出的紧凑令牌验签，随后逐一检查和风天气规定的头部及载荷字段。
     *
     * @param token 签发的紧凑 JWT
     * @param key 本次临时密钥对的公钥
     * @param now 预期签名时刻
     * @throws GeneralSecurityException JDK 验签失败
     */
    private static void verify(String token, PublicKey key, Instant now) throws GeneralSecurityException {
        String[] parts = token.split("\\.", -1);
        assertThat(parts.length).isEqualTo(3);
        Base64.Decoder decoder = Base64.getUrlDecoder();
        Signature signature = Signature.getInstance("Ed25519");
        signature.initVerify(key);
        signature.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(signature.verify(decoder.decode(parts[2]))).isTrue();

        JsonNode header = JSON.readTree(decoder.decode(parts[0]));
        assertThat(header.path("alg").asString()).isEqualTo("EdDSA");
        assertThat(header.path("kid").asString()).isEqualTo("ABCDE12345");
        JsonNode claims = JSON.readTree(decoder.decode(parts[1]));
        assertThat(claims.path("iss").asString()).isEqualTo("Q12345ABCD");
        assertThat(claims.path("sub").asString()).isEqualTo("ABCDE23456");
        long issued = now.getEpochSecond() - 30;
        assertThat(claims.path("iat").asLong()).isEqualTo(issued);
        assertThat(claims.path("exp").asLong()).isEqualTo(issued + 900);
    }

}
