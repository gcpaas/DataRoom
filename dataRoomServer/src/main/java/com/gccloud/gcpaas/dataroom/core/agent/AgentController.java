package com.gccloud.gcpaas.dataroom.core.agent;

import com.gccloud.gcpaas.dataroom.core.bean.Resp;
import com.gccloud.gcpaas.dataroom.core.constant.DataRoomRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Agent 对话基础信息接口。仅开发者及以上角色可用，与对话入口权限保持一致。
 */
@Tag(name = "Agent对话", description = "查询Agent对话功能当前使用的模型基础信息。")
@RestController
@RequestMapping("/dataRoom/agent")
public class AgentController {

    @Resource
    private AgentProperties agentProperties;

    @Resource
    private AgentTaskService tasks;

    @Resource
    private AgentImageStorage images;

    @PostMapping(value = "/attachment/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresRoles(DataRoomRole.DEVELOPER)
    @Operation(summary = "上传对话参考图", description = "按上传顺序返回图片编号，仅限当前任务，不写入素材库")
    public Resp<List<String>> upload(
            @Parameter(description = "当前用户的任务线程ID") @RequestParam("threadId") String threadId,
            @Parameter(description = "1 至 3 张 PNG/JPEG，每张最多 5 MB") @RequestParam("file") List<MultipartFile> files) {
        return Resp.success(images.upload(tasks.getOwnedByThreadId(threadId), files));
    }

    @GetMapping("/attachment/image")
    @RequiresRoles(DataRoomRole.DEVELOPER)
    @Operation(summary = "预览对话参考图", description = "返回当前用户指定任务下的 PNG/JPEG 文件流")
    public ResponseEntity<byte[]> image(
            @Parameter(description = "任务线程ID") @RequestParam("threadId") String threadId,
            @Parameter(description = "参考图编号") @RequestParam("id") String id) {
        byte[] bytes = images.read(tasks.getOwnedByThreadId(threadId), id);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).header("X-Content-Type-Options", "nosniff")
                .contentType(MediaType.parseMediaType(AgentImageStorage.mimeType(id))).body(bytes);
    }

    @GetMapping("/model")
    @RequiresRoles(value = DataRoomRole.DEVELOPER)
    @Operation(summary = "模型信息", description = "返回当前Agent使用的大模型提供方与名称，不包含密钥等敏感配置")
    public Resp<Map<String, Object>> model() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("provider", agentProperties.getModel().getProvider());
        info.put("modelName", agentProperties.getModel().getModelName());
        info.put("visionEnabled", agentProperties.getModel().isVisionEnabled());
        return Resp.success(info);
    }
}
