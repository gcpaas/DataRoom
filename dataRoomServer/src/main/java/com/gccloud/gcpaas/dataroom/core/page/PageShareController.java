package com.gccloud.gcpaas.dataroom.core.page;

import com.gccloud.gcpaas.dataroom.core.bean.Resp;
import com.gccloud.gcpaas.dataroom.core.constant.DataRoomRole;
import com.gccloud.gcpaas.dataroom.core.page.dto.PageShareSaveDto;
import com.gccloud.gcpaas.dataroom.core.page.service.PageShareService;
import com.gccloud.gcpaas.dataroom.core.page.vo.PageShareVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.apache.shiro.authz.annotation.RequiresRoles;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Controller
@Tag(name = "页面分享", description = "管理页面分享配置，并按页面编码查询分享详情。")
@RequestMapping("/dataRoom/page/share")
public class PageShareController {

    @Resource
    private PageShareService pageShareService;

    @Operation(summary = "查询页面分享详情", description = "根据页面编码查询页面对应的分享配置。")
    @GetMapping("/detail/{pageCode}")
    @RequiresRoles(value = DataRoomRole.DEVELOPER)
    public Resp<PageShareVo> detail(@PathVariable("pageCode") String pageCode) {
        return Resp.success(pageShareService.detail(pageCode));
    }

    @Operation(summary = "保存页面分享配置", description = "根据提交的配置创建或更新页面分享信息。")
    @PostMapping("/save")
    @RequiresRoles(value = DataRoomRole.DEVELOPER)
    public Resp<PageShareVo> save(@RequestBody PageShareSaveDto dto) {
        return Resp.success(pageShareService.save(dto));
    }
}
