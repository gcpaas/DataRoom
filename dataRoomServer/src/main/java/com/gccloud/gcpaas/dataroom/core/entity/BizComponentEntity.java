package com.gccloud.gcpaas.dataroom.core.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import com.gccloud.gcpaas.dataroom.core.bizcomponent.BizComponentDefinition;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@TableName(value = "dr_biz_component", autoResultMap = true)
public class BizComponentEntity extends BaseEntity {
    private String code;
    private String name;
    private String kind;
    private String parentCode;
    private String thumbnail;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private BizComponentDefinition draft;
    @TableField(typeHandler = JacksonTypeHandler.class)
    private BizComponentDefinition published;
    private Integer publishedRevision;
    private Integer revision;
}
