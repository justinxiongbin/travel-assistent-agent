package com.yq.travel.agent.planning;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.yq.travel.agent.common.AgentLogPolicy;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.middleware.ModelCallInput;
import io.agentscope.core.model.ChatUsage;
import io.agentscope.core.model.GenerateOptions;
import io.agentscope.core.model.ToolSchema;

import java.util.List;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import static com.yq.travel.agent.common.AgentLogPolicy.text;

/** 只投影本次模型调用的业务数据。禁止序列化客户端、完整 GenerateOptions、推理块、元数据及 HTTP 头。 */
final class ModelLogData {

    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    private static final String MASK = "[已隐藏]";

    private static final Pattern PRIVATE_FIELD = Pattern.compile(
            "(?i)password|passwd|pwd|secret|token|authorization|cookie|api[_-]?key|signature|credential|"
                    + "reasoning|thinking|headers|username|nickname|avatar|phone|mobile|email|address|"
                    + "preference|sessionId|accountId|userId|previewId|longitude|latitude|^(lng|lat|key|origin|returnPoint|stay)$");

    private ModelLogData() {
    }

    static String request(ModelCallInput input, boolean details) {
        return render(() -> {
            ObjectNode data = JSON.createObjectNode();
            data.put("model", text(input.model().getModelName(), true));
            GenerateOptions options = input.options();
            if (options != null) {
                data.put("stream", options.getStream());
                data.put("parallel_tool_calls", options.getParallelToolCalls());
                if (options.getTemperature() != null) {
                    data.put("temperature", options.getTemperature());
                }
                if (options.getResponseFormat() != null) {
                    var format = options.getResponseFormat();
                    data.put("response_format", format.getType());
                    if (details && format.getJsonSchema() != null) {
                        data.set("schema", clean(JSON.valueToTree(format.getJsonSchema().getSchema()), 0));
                    }
                }
            }
            ArrayNode messages = data.putArray("messages");
            for (Msg msg : input.messages()) {
                messages.add(message(msg, details));
            }
            ArrayNode tools = data.putArray("tools");
            if (input.tools() != null) {
                for (ToolSchema tool : input.tools()) {
                    if (details) {
                        ObjectNode item = tools.addObject().put("name", text(tool.getName(), true));
                        item.put("description", text(tool.getDescription(), true));
                        item.set("parameters", clean(JSON.valueToTree(tool.getParameters()), 0));
                    } else {
                        tools.add(text(tool.getName(), true));
                    }
                }
            }
            return data;
        });
    }

    static String reply(List<String> chunks, List<ToolUseBlock> tools, ChatUsage usage, boolean details) {
        return render(() -> {
            ObjectNode data = JSON.createObjectNode().put("role", "ASSISTANT");
            content(data, String.join("", chunks), details);
            for (ToolUseBlock tool : tools) {
                toolCall(data, tool, details);
            }
            if (usage != null) {
                data.putObject("usage").put("input_tokens", usage.getInputTokens())
                        .put("output_tokens", usage.getOutputTokens());
            }
            return data;
        });
    }

    private static ObjectNode message(Msg msg, boolean details) {
        ObjectNode data = JSON.createObjectNode().put("role", msg.getRole().name());
        StringBuilder content = new StringBuilder();
        for (ContentBlock block : msg.getContent()) {
            if (block instanceof TextBlock text) {
                content.append(text.getText());
            } else if (block instanceof ToolUseBlock call) {
                toolCall(data, call, details);
            } else if (block instanceof ToolResultBlock result) {
                ObjectNode item = data.withArray("tool_results").addObject().put("name", text(result.getName(), true));
                StringBuilder output = new StringBuilder();
                for (ContentBlock part : result.getOutput()) {
                    if (part instanceof TextBlock text) {
                        output.append(text.getText());
                    }
                }
                if (details && "searchGuide".equals(result.getName())) {
                    guideContent(item, output.toString());
                } else {
                    content(item, output.toString(), details);
                }
            }
        }
        content(data, content.toString(), details);
        return data;
    }

    /** 只在日志副本中解开 SDK 的 JSON 字符串，再按 searchGuide 的正文和来源分开脱敏。 */
    private static void guideContent(ObjectNode item, String output) {
        String value = output;
        if (output.stripLeading().startsWith("\"")) {
            try {
                value = JSON.readValue(output, String.class);
            } catch (JsonProcessingException ex) {
                item.put("content", "[工具结果格式异常，已隐藏]");
                return;
            }
        }
        String separator = "\n来源：";
        int offset = value.lastIndexOf(separator);
        if (offset < 0) {
            content(item, value, true);
            return;
        }
        String body = value.substring(0, offset);
        item.put("content", AgentLogPolicy.evidence(body));
        item.put("source", AgentLogPolicy.evidence(value.substring(offset + separator.length())));
        item.put("contentLength", body.codePointCount(0, body.length()));
    }

    private static void toolCall(ObjectNode data, ToolUseBlock call, boolean details) {
        ObjectNode item = data.withArray("tool_calls").addObject().put("name", text(call.getName(), true));
        if (details) {
            item.set("arguments", clean(JSON.valueToTree(call.getInput()), 0));
        }
    }

    private static void content(ObjectNode data, String value, boolean details) {
        if (value.isEmpty()) {
            return;
        }
        String stripped = value.stripLeading();
        if (details && (stripped.startsWith("{") || stripped.startsWith("["))) {
            // 用户上下文与行程结构化结果是 JSON 文本；按字段脱敏，不能直接输出整串。
            try {
                data.set("content", clean(JSON.readTree(value), 0));
            } catch (JsonProcessingException ex) {
                data.put("content", "[JSON 格式异常，已隐藏]");
            }
        } else {
            data.put("content", text(value, details));
        }
    }

    /** 仅处理日志副本；嵌套参数与结构化回复同样不能带出凭据、精确坐标或记忆。 */
    private static JsonNode clean(JsonNode node, int depth) {
        if (depth > 12) {
            return TextNode.valueOf("[层级过深]");
        }
        if (node.isObject()) {
            ObjectNode out = JSON.createObjectNode();
            node.properties().forEach(entry -> {
                String key = entry.getKey();
                out.set(text(key, true), PRIVATE_FIELD.matcher(key).find()
                        ? TextNode.valueOf(MASK) : clean(entry.getValue(), depth + 1));
            });
            return out;
        }
        if (node.isArray()) {
            ArrayNode out = JSON.createArrayNode();
            for (JsonNode item : node) {
                out.add(clean(item, depth + 1));
            }
            return out;
        }
        if (node.isTextual()) {
            return TextNode.valueOf(text(node.asText(), true));
        }
        return node.isNumber() && MASK.equals(text(node.asText(), true)) ? TextNode.valueOf(MASK) : node;
    }

    /** 诊断信息异常不得阻断实际请求，也不回退到打印原文或异常详情。 */
    private static String render(Supplier<ObjectNode> build) {
        try {
            return AgentLogPolicy.limit(build.get().toString(), 32768);
        } catch (RuntimeException ignored) {
            return "[无法生成脱敏日志]";
        }
    }
}
