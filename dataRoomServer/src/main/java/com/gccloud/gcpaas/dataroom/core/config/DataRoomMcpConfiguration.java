package com.gccloud.gcpaas.dataroom.core.config;

import com.gccloud.gcpaas.dataroom.core.dataset.DatasetController;
import com.gccloud.gcpaas.dataroom.core.mcp.BizComponentMcpToolService;
import com.gccloud.gcpaas.dataroom.core.mcp.ChartComponentMcpToolService;
import com.gccloud.gcpaas.dataroom.core.mcp.McpToolBinding;
import com.gccloud.gcpaas.dataroom.core.mcp.PageConfigMcpToolService;
import com.gccloud.gcpaas.dataroom.core.page.PageController;
import com.gccloud.gcpaas.dataroom.core.resources.ResourceController;
import io.modelcontextprotocol.common.McpTransportContext;
import io.modelcontextprotocol.server.McpServer;
import io.modelcontextprotocol.server.McpServerFeatures.SyncToolSpecification;
import io.modelcontextprotocol.server.McpSyncServer;
import io.modelcontextprotocol.server.transport.HttpServletStreamableServerTransportProvider;
import io.modelcontextprotocol.spec.McpSchema.CallToolResult;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.subject.Subject;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.Callable;

@Slf4j
@Configuration
public class DataRoomMcpConfiguration {
    private static final String ENDPOINT = "/mcp";
    private static final String SUBJECT = "dataroom.shiro.subject";

    @Bean
    HttpServletStreamableServerTransportProvider mcpTransport() {
        return HttpServletStreamableServerTransportProvider.builder().mcpEndpoint(ENDPOINT)
                .contextExtractor(request -> McpTransportContext.create(Map.of(SUBJECT, SecurityUtils.getSubject())))
                .build();
    }

    @Bean
    ServletRegistrationBean<HttpServletStreamableServerTransportProvider> mcpServlet(HttpServletStreamableServerTransportProvider transport) {
        var registration = new ServletRegistrationBean<>(transport, ENDPOINT);
        registration.setAsyncSupported(true);
        return registration;
    }

    @Bean(destroyMethod = "close")
    McpSyncServer mcpServer(HttpServletStreamableServerTransportProvider transport, DatasetController datasets,
                            PageController pages, ChartComponentMcpToolService components,
                            PageConfigMcpToolService pageConfig, ResourceController resources,
                            BizComponentMcpToolService bizComponents) {
        var tools = McpToolBinding.from(datasets, pages, components, pageConfig, resources, bizComponents).stream()
                .map(DataRoomMcpConfiguration::toolSpecification).toList();
        String version = Objects.toString(DataRoomMcpConfiguration.class.getPackage().getImplementationVersion(), "dev");
        return McpServer.sync(transport).serverInfo("dataroom-mcp-server", version).tools(tools).build();
    }

    private static SyncToolSpecification toolSpecification(McpToolBinding binding) {
        return SyncToolSpecification.builder().tool(binding.tool()).callHandler((exchange, request) -> {
            // SDK 可以在工作线程执行回调，每次调用仅绑定当前 HTTP 请求的 Shiro 身份。
            var subject = (Subject) exchange.transportContext().get(SUBJECT);
            if (subject == null || !subject.isAuthenticated()) return new CallToolResult("未登录", true);
            try {
                return subject.execute((Callable<CallToolResult>) () -> new CallToolResult(
                        binding.call(request.arguments() == null ? Map.of() : request.arguments()), false));
            } catch (RuntimeException e) {
                log.error(ExceptionUtils.getStackTrace(e));
                return new CallToolResult("工具调用失败，请检查权限和参数", true);
            }
        }).build();
    }
}
