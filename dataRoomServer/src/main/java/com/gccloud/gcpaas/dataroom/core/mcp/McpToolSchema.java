package com.gccloud.gcpaas.dataroom.core.mcp;

import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.github.victools.jsonschema.generator.*;
import com.github.victools.jsonschema.module.jackson.JacksonModule;
import com.github.victools.jsonschema.module.jackson.JacksonOption;
import com.github.victools.jsonschema.module.swagger2.Swagger2Module;
import io.agentscope.core.tool.ToolParam;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.web.bind.annotation.RequestParam;

import java.lang.reflect.Method;
import java.lang.reflect.Type;
import java.lang.reflect.Parameter;

public final class McpToolSchema {
    private static final SchemaGenerator GENERATOR;
    static {
        var builder = new SchemaGeneratorConfigBuilder(SchemaVersion.DRAFT_2020_12, OptionPreset.PLAIN_JSON);
        builder.forFields().withDescriptionResolver(field -> {
            var param = field.getAnnotationConsideringFieldAndGetter(ToolParam.class);
            return param == null || param.description().isEmpty() ? null : param.description();
        }).withRequiredCheck(field -> {
            var param = field.getAnnotationConsideringFieldAndGetter(ToolParam.class);
            var schema = field.getAnnotationConsideringFieldAndGetter(Schema.class);
            return param != null ? param.required() : schema == null || schema.requiredMode() != Schema.RequiredMode.NOT_REQUIRED;
        });
        GENERATOR = new SchemaGenerator(builder.with(new JacksonModule(JacksonOption.RESPECT_JSONPROPERTY_REQUIRED))
                .with(new Swagger2Module()).with(Option.PLAIN_DEFINITION_KEYS, Option.EXTRA_OPEN_API_FORMAT_VALUES)
                .without(Option.SCHEMA_VERSION_INDICATOR).build());
    }
    private McpToolSchema() {}

    public static String generateForType(Type type) {
        return GENERATOR.generateSchema(type).toString();
    }

    static String parameterName(Parameter parameter) {
        var annotation = parameter.getAnnotation(ToolParam.class);
        return annotation != null ? annotation.name() : parameter.getName();
    }

    static String forMethod(Method method) {
        var root = JsonNodeFactory.instance.objectNode().put("type", "object").put("additionalProperties", false);
        var properties = root.putObject("properties");
        var required = root.putArray("required");
        for (var parameter : method.getParameters()) {
            var node = GENERATOR.generateSchema(parameter.getParameterizedType());
            var param = parameter.getAnnotation(ToolParam.class);
            var request = parameter.getAnnotation(RequestParam.class);
            if (param != null && !param.description().isBlank()) node.put("description", param.description());
            properties.set(parameterName(parameter), node);
            if (param != null ? param.required() : request == null || request.required()) required.add(parameterName(parameter));
        }
        return root.toString();
    }
}
