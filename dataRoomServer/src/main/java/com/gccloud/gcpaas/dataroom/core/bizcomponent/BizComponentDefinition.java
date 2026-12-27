package com.gccloud.gcpaas.dataroom.core.bizcomponent;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

// MVC 和 MyBatis 的 JSON 映射器版本不同，接口与存储之间只传递普通 Java 类型。
@Schema(description = "业务组件定义，草稿和发布版本使用相同结构")
public record BizComponentDefinition(
        @NotNull @Schema(description = "Vue 单文件组件源码，发布时不能为空") String source,
        @NotNull @Schema(description = "包含 properties、fields、events 和 mock 四个数组") Map<String, Object> config) {
}
