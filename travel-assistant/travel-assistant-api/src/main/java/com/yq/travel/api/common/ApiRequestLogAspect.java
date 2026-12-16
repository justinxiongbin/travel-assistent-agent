package com.yq.travel.api.common;

import com.yq.travel.api.model.Credentials;
import com.yq.travel.api.model.PreviewRequest;
import com.yq.travel.api.model.RegistrationRequest;
import com.yq.travel.api.model.TripMapRequest;
import com.yq.travel.api.model.WorkspaceCommand;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.servlet.HandlerMapping;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/** 只提取控制器已绑定的安全字段，不读取原始请求流，不代理 SSE 响应。 */
@Aspect
@Component
public class ApiRequestLogAspect {

    private static final int QUESTION_LIMIT = 120;

    private static final Set<String> ACTIONS = Set.of(
            "start", "selectChat", "deleteChat", "saveDraft", "rename", "reschedule", "updateRoute",
            "deleteTrip", "decide", "preferences", "memory", "commit");

    private static final Pattern CONTROLS = Pattern.compile("[\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]+");

    private static final Pattern SENSITIVE = Pattern.compile(
            "(?iu)密码|口令|验证码|密钥|身份证|护照|银行卡|手机号|家庭住址|我家住|收货地址|"
                    + "authorization|bearer|password|passwd|token|secret|cookie|api[_ -]?key|"
                    + "(?:key|pwd|signature)\\s*[:=：]|://|www\\.|@|(?:\\p{Nd}[\\s-]*){7}|"
                    + "\\d{1,3}\\.\\d+\\s*[,， ]\\s*-?\\d{1,3}\\.\\d+|[a-z0-9_-]{28,}");

    private final boolean logQuestion;

    /**
     * 设置是否允许记录经脱敏、限长的问题摘要。
     *
     * @param logQuestion 本地调试开关，未启用时只记录问题长度
     */
    public ApiRequestLogAspect(@Value("${travel.api.log-question:false}") boolean logQuestion) {
        this.logQuestion = logQuestion;
    }

    /**
     * 在 Spring MVC 完成参数绑定、业务方法执行前记录调用信息。
     *
     * @param joinPoint 已解析参数的游客控制器调用
     */
    @Before("execution(public * com.yq.travel.api.controller..*.*(..))")
    public void logRequest(JoinPoint joinPoint) {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes)) {
            return;
        }
        HttpServletRequest request = attributes.getRequest();
        Map<String, Object> fields = new LinkedHashMap<>();
        // 只识别指定 DTO。字符串入参可能是 Authorization，不序列化参数数组或未知对象。
        for (Object argument : joinPoint.getArgs()) {
            if (argument instanceof PreviewRequest preview && preview.question() != null) {
                fields.put("version", preview.version());
                String question = preview.question();
                fields.put("questionLength", question.codePointCount(0, question.length()));
                if (logQuestion) {
                    fields.put("question", summary(question));
                }
                fields.put("regenerate", preview.regenerate());
                fields.put("aiConsent", preview.aiConsent());
            } else if (argument instanceof WorkspaceCommand command) {
                commandFields(command, fields);
            } else if (argument instanceof TripMapRequest map) {
                fields.put("revision", map.revision());
                fields.put("aiConsent", map.aiConsent());
                if (map.visitIndex() != null) {
                    fields.put("visitIndex", map.visitIndex());
                }
            } else if (argument instanceof Credentials || argument instanceof RegistrationRequest) {
                fields.put("账号凭据", "已隐藏");
            }
        }
        // 静态底图只展示缩放级别与尺寸，不输出精确位置或原始查询串。
        if ("/api/v1/map/static".equals(request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE))) {
            for (String name : List.of("zoom", "width", "height")) {
                String value = request.getParameter(name);
                if (value != null && value.matches("[0-9]{1,9}")) {
                    fields.put(name, value);
                }
            }
        }
        ApiTraceFilter.logStart(request, fields);
    }

    /**
     * 记录工作区动作及控制参数，不输出行程名称、地址、偏好原文和预览凭据。
     *
     * @param command 客户端提交的工作区命令
     * @param fields 当前请求的安全字段集合
     */
    private static void commandFields(WorkspaceCommand command, Map<String, Object> fields) {
        fields.put("version", command.getVersion());
        String action = command.getAction();
        fields.put("action", action != null && ACTIONS.contains(action) ? action : "未知操作");
        if (command.getAccept() != null) {
            fields.put("accept", command.getAccept());
        }
        if (command.getEnabled() != null) {
            fields.put("enabled", command.getEnabled());
        }
        if (command.getPreferences() != null) {
            fields.put("preferenceCount", command.getPreferences().size());
        }
    }

    /**
     * 先处理整条问题中的敏感内容与换行，再按 Unicode 码点截取摘要。
     *
     * @param question 经 MVC 校验的当轮问题
     * @return 可记录在单行日志中的摘要，命中敏感特征时整条隐藏
     */
    private static String summary(String question) {
        String text = CONTROLS.matcher(question).replaceAll(" ").strip();
        if (SENSITIVE.matcher(text).find()) {
            return "[已隐藏]";
        }
        if (text.codePointCount(0, text.length()) <= QUESTION_LIMIT) {
            return text;
        }
        return text.substring(0, text.offsetByCodePoints(0, QUESTION_LIMIT)) + "…";
    }

}
