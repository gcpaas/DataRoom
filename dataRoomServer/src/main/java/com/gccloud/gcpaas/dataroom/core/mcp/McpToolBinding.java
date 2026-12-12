package com.gccloud.gcpaas.dataroom.core.mcp;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.agentscope.core.tool.Tool;
import io.modelcontextprotocol.json.McpJsonMapper;
import io.modelcontextprotocol.spec.McpSchema;
import org.springframework.aop.support.AopUtils;
import org.springframework.util.ReflectionUtils;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** 从显式注册的 Spring Bean 提取工具；调用代理而不是底层对象，以保留鉴权与审计。 */
public final class McpToolBinding {
    private static final ObjectMapper MAPPER = new ObjectMapper().registerModule(new JavaTimeModule());
    private final Object bean;
    private final Method method;
    private final String rawSchema;
    private final McpSchema.Tool tool;

    private McpToolBinding(Object bean, Method method) {
        this.bean = bean;
        this.method = AopUtils.selectInvocableMethod(method, bean.getClass());
        Tool annotation = method.getAnnotation(Tool.class);
        this.rawSchema = McpToolSchema.forMethod(method);
        this.tool = McpSchema.Tool.builder().name(annotation.name()).description(annotation.description())
                .inputSchema(McpJsonMapper.getDefault(), ToolSchemaInlineSupport.normalizeInputSchema(annotation.name(), rawSchema)).build();
    }

    public static List<McpToolBinding> from(Object... beans) {
        return Arrays.stream(beans).flatMap(bean -> Arrays.stream(AopUtils.getTargetClass(bean).getMethods())
                .filter(method -> method.isAnnotationPresent(Tool.class))
                .map(method -> new McpToolBinding(bean, method))).toList();
    }

    public String rawSchema() { return rawSchema; }
    public McpSchema.Tool tool() { return tool; }

    public String call(Map<String, Object> arguments) {
        if (!tool.inputSchema().properties().keySet().containsAll(arguments.keySet())
                || tool.inputSchema().required().stream().anyMatch(key -> arguments.get(key) == null)) {
            throw new IllegalArgumentException("工具参数与公开的输入定义不符");
        }
        var args = Arrays.stream(method.getParameters()).map(param -> MAPPER.convertValue(arguments.get(McpToolSchema.parameterName(param)),
                MAPPER.getTypeFactory().constructType(param.getParameterizedType()))).toArray();
        Object result = ReflectionUtils.invokeMethod(method, bean, args);
        return MAPPER.valueToTree(result).toString();
    }
}
