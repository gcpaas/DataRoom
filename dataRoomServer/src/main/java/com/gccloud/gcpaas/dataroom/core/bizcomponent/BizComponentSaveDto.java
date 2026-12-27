package com.gccloud.gcpaas.dataroom.core.bizcomponent;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "业务组件编辑，未提供草稿时仅更新元数据")
public record BizComponentSaveDto(
        @Size(max = 50) String code,
        @NotBlank @Size(max = 100) String name,
        @Pattern(regexp = "directory|component") String kind,
        @NotBlank @Size(max = 50) String parentCode,
        @Size(max = 500) String thumbnail,
        @Schema(description = "当前编辑版本，新建时留空") Integer revision,
        @Valid @Schema(description = "source 和 config，最多 1 MiB") BizComponentDefinition draft,
        @Schema(description = "同时发布本次草稿") boolean publish) {
}
