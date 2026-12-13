package com.gccloud.gcpaas.dataroom.core.sys;

import com.gccloud.gcpaas.dataroom.core.bean.Resp;
import com.gccloud.gcpaas.dataroom.core.config.DataRoomConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "系统密钥", description = "提供前端请求数据加密所需的系统公钥。")
@RestController
@RequestMapping("/dataRoom/sys")
@RequiredArgsConstructor
public class SystemKeyController {
    private final DataRoomConfig config;

    @Operation(summary = "获取前端加密使用的 RSA 公钥", description = "获取前端用于请求数据加密的 RSA 公钥。")
    @GetMapping("/publicKey")
    public Resp<String> publicKey() {
        return Resp.success(config.getPublicKey());
    }
}
