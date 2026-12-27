package com.gccloud.gcpaas.dataroom.core.mcp;

import com.gccloud.gcpaas.dataroom.core.bean.Resp;
import com.gccloud.gcpaas.dataroom.core.bizcomponent.BizComponentDefinition;
import com.gccloud.gcpaas.dataroom.core.bizcomponent.BizComponentSaveDto;
import com.gccloud.gcpaas.dataroom.core.bizcomponent.service.BizComponentService;
import com.gccloud.gcpaas.dataroom.core.constant.DataRoomRole;
import com.gccloud.gcpaas.dataroom.core.entity.BizComponentEntity;
import com.gccloud.gcpaas.dataroom.core.exception.DataRoomException;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.stereotype.Component;

import java.util.List;

@Tag(name = "业务组件MCP", description = "查询业务组件并开发草稿，不提供发布、删除操作。")
@Component
@RequiredArgsConstructor
public class BizComponentMcpToolService {
    private final BizComponentService service;

    public record ComponentInfo(String code, String name, String kind, String parentCode, Integer revision,
                                Integer publishedRevision, BizComponentDefinition draft) {
        static ComponentInfo from(BizComponentEntity item) {
            return new ComponentInfo(item.getCode(), item.getName(), item.getKind(), item.getParentCode(),
                    item.getRevision(), item.getPublishedRevision(), item.getDraft());
        }
    }

    @RequiresRoles(DataRoomRole.DEVELOPER)
    @Operation(summary = "查询业务组件目录和列表")
    @Tool(name = "listBizComponents", description = "查询业务组件和目录摘要，不含源码。按 parentCode 从 root 还原层级，kind 为 directory 或 component。")
    public Resp<List<ComponentInfo>> listBizComponents() {
        return Resp.success(service.catalog().stream().map(ComponentInfo::from).toList());
    }

    @RequiresRoles(DataRoomRole.DEVELOPER)
    @Operation(summary = "读取业务组件草稿")
    @Tool(name = "getBizComponentDetail", description = "按业务组件编码读取最新 draft（Vue 源码和配置）、revision 和 publishedRevision，编辑前必读。")
    public Resp<ComponentInfo> getBizComponentDetail(
            @ToolParam(name = "code", description = "业务组件编码", required = true) String code) {
        return Resp.success(ComponentInfo.from(component(code)));
    }

    @RequiresRoles(DataRoomRole.DEVELOPER)
    @Operation(summary = "创建业务组件草稿")
    @Tool(name = "createBizComponent", description = "经用户确认后创建可复用业务组件草稿，返回组件编码，不发布。")
    public Resp<String> createBizComponent(
            @ToolParam(name = "name", description = "组件名称，最多100个字符", required = true) String name,
            @ToolParam(name = "parentCode", description = "已有目录编码，根目录传 root", required = true) String parentCode,
            @ToolParam(name = "draft", description = "完整草稿，含 source 和 config（properties、fields、events、mock 四个数组）", required = true) BizComponentDefinition draft) {
        BizComponentDraftValidator.validate(draft);
        return Resp.success(service.save(new BizComponentSaveDto(null, name, "component", parentCode,
                null, null, draft, false)));
    }

    @RequiresRoles(DataRoomRole.DEVELOPER)
    @Operation(summary = "更新业务组件草稿")
    @Tool(name = "updateBizComponent", description = "经用户确认后整体替换业务组件草稿，保留名称、目录和封面，返回组件编码，不发布。冲突时重新读取并确认。")
    public Resp<String> updateBizComponent(
            @ToolParam(name = "code", description = "业务组件编码", required = true) String code,
            @ToolParam(name = "revision", description = "读取草稿时的 revision，不是 publishedRevision", required = true) Integer revision,
            @ToolParam(name = "draft", description = "完整草稿，含 source 和 config（properties、fields、events、mock 四个数组）", required = true) BizComponentDefinition draft) {
        BizComponentEntity current = component(code);
        BizComponentDraftValidator.validate(draft);
        return Resp.success(service.save(new BizComponentSaveDto(current.getCode(), current.getName(), "component",
                current.getParentCode(), current.getThumbnail(), revision, draft, false)));
    }

    private BizComponentEntity component(String code) {
        if (StringUtils.isBlank(code)) throw new DataRoomException("缺少业务组件编码");
        BizComponentEntity item = service.detail(code);
        if (!"component".equals(item.getKind())) throw new DataRoomException("目录不支持编辑草稿");
        return item;
    }
}
