package com.gccloud.gcpaas.dataroom.core.bizcomponent;

import com.gccloud.gcpaas.dataroom.core.bean.Resp;
import com.gccloud.gcpaas.dataroom.core.bizcomponent.service.BizComponentService;
import com.gccloud.gcpaas.dataroom.core.constant.DataRoomRole;
import com.gccloud.gcpaas.dataroom.core.entity.BizComponentEntity;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "业务组件")
@RestController
@RequiredArgsConstructor
@RequestMapping("/dataRoom/bizComponent")
public class BizComponentController {
    private final BizComponentService service;

    @GetMapping("/list")
    @RequiresRoles(DataRoomRole.DEVELOPER)
    @Operation(summary = "查询业务组件目录树及卡片摘要")
    public Resp<List<BizComponentEntity>> list() {
        return Resp.success(service.catalog());
    }

    @GetMapping("/detail/{code}")
    @RequiresRoles(DataRoomRole.DEVELOPER)
    @Operation(summary = "读取业务组件编辑稿")
    public Resp<BizComponentEntity> detail(@PathVariable("code") String code) {
        return Resp.success(service.detail(code));
    }

    @GetMapping("/runtime/{code}")
    @RequiresRoles(DataRoomRole.SHARER)
    @Operation(summary = "读取已发布业务组件，分享访问须提供引用页面编码")
    public Resp<BizComponentDefinition> runtime(@PathVariable("code") String code,
                                                @RequestParam(value = "pageCode", required = false) String pageCode) {
        return Resp.success(service.runtime(code, pageCode));
    }

    @PostMapping("/save")
    @RequiresRoles(DataRoomRole.DEVELOPER)
    @Operation(summary = "保存业务组件或目录，可同步发布")
    public Resp<String> save(@Valid @RequestBody BizComponentSaveDto dto) {
        return Resp.success(service.save(dto));
    }

    @PostMapping("/delete/{code}")
    @RequiresRoles(DataRoomRole.DEVELOPER)
    @Operation(summary = "删除未引用的业务组件或空目录")
    public Resp<Boolean> delete(@PathVariable("code") String code) {
        service.delete(code);
        return Resp.success(true);
    }
}
