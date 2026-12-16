package com.yq.travel.agent.common;

import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 模型日志和知识库命中日志共用的明细开关、脱敏及单行长度限制。只处理日志副本。 */
public final class AgentLogPolicy {

    private static final String MASK = "[已隐藏]";

    private static final Pattern PERSONAL = Pattern.compile("身份证|护照|银行卡|手机号|家庭住址|我家住|收货地址|@");

    private static final Pattern PRIVATE_TEXT = Pattern.compile(
            "(?iu)密码|口令|验证码|密钥|"
                    + "authorization|bearer|password|passwd|token|secret|cookie|api[_ -]?key|"
                    + "(?:key|pwd|signature)\\s*[:=：]|://|www\\.|(?:\\p{Nd}[\\s-]*){7}|"
                    + "\\d{1,3}\\.\\d+\\s*[,， ]\\s*-?\\d{1,3}\\.\\d+|[a-z0-9_-]{28,}|"
                    + "</?(?:think|reasoning)|reasoning_content|本次偏好：");

    private static final Pattern TRAVEL_DATE = Pattern.compile(
            "(?<!\\d)(?:19|20)\\d{2}-(?:0[1-9]|1[0-2])-(?:0[1-9]|[12]\\d|3[01])(?!\\d)");

    private static final Pattern CONTROLS = Pattern.compile("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]+");

    private static final Pattern SENTENCES = Pattern.compile("(?<=[。！？；])");

    private static final Pattern LINK = Pattern.compile(
            "(?i)(?:[a-z][a-z0-9+.-]{0,30}://|www\\.)[^\\s\\p{Z}<>\"，。；！？、]+");

    private static final Pattern PRIVATE_VALUE = Pattern.compile(
            "(?iu)-?\\d{1,3}\\.\\d+\\s*[,， ]\\s*-?\\d{1,3}\\.\\d+"
                    + "|[a-z0-9_-]{28,}|\\p{Nd}(?:[ \\t-]*\\p{Nd}){6,}+X?");

    private AgentLogPolicy() {
    }

    /** 即使显式配置明细，生产环境或关闭问题日志时也不输出问答及文档内容。 */
    public static boolean detailsEnabled(Environment environment) {
        return environment.acceptsProfiles(Profiles.of("(dev | test) & !prod"))
                && environment.getProperty("travel.agent.model-log.details", Boolean.class, false)
                && environment.getProperty("travel.api.log-question", Boolean.class, true);
    }

    /** 普通用户输入、模型输出和未知工具仍按整字段保护。 */
    public static String text(String value, boolean details) {
        if (value == null) {
            return null;
        }
        if (!details) {
            return "[长度=" + value.codePointCount(0, value.length()) + "]";
        }
        return safeLine(value, false);
    }

    /** 资料中的链接和长号码局部遮盖，疑似个人信息按句隐藏，凭据等高风险内容仍按字段隐藏。 */
    public static String evidence(String value) {
        if (value == null || value.isBlank()) {
            return "-";
        }
        String withoutLinks = LINK.matcher(value).replaceAll("[链接已隐藏]");
        String masked = PRIVATE_VALUE.matcher(withoutLinks).replaceAll(
                match -> TRAVEL_DATE.matcher(match.group()).matches() ? match.group() : MASK);
        return safeLine(masked, true);
    }

    private static String safeLine(String value, boolean evidence) {
        String line = CONTROLS.matcher(value).replaceAll(" ");
        // 先对完整字段检查高风险内容，避免分句时丢失敏感标记。规范日期不作为长号码处理。
        if (PRIVATE_TEXT.matcher(TRAVEL_DATE.matcher(line).replaceAll("#")).find()) {
            return MASK;
        }
        if (PERSONAL.matcher(line).find()) {
            if (!evidence) {
                return MASK;
            }
            line = SENTENCES.splitAsStream(line)
                    .map(sentence -> PERSONAL.matcher(sentence).find() ? MASK : sentence)
                    .collect(Collectors.joining());
        }
        return limit(line, 8192);
    }

    public static String limit(String value, int max) {
        return value.codePointCount(0, value.length()) <= max ? value
                : value.substring(0, value.offsetByCodePoints(0, max)) + "…[已截断]";
    }
}
