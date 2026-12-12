package com.gccloud.gcpaas.core.component;

import com.gccloud.gcpaas.dataroom.core.agent.AgentProperties;
import com.gccloud.gcpaas.dataroom.core.agent.DataRoomAgentConfiguration;
import com.gccloud.gcpaas.dataroom.core.agent.InternalMcpTokenService;
import com.gccloud.gcpaas.dataroom.server.DataRoomApplication;
import com.gccloud.gcpaas.dataroom.core.user.service.TokenService;
import com.gccloud.gcpaas.dataroom.core.entity.OperationLogEntity;
import com.gccloud.gcpaas.dataroom.core.operationlog.service.OperationLogService;
import org.awaitility.Awaitility;
import io.agentscope.harness.agent.HarnessAgent;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.URI;
import java.net.http.*;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = DataRoomApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"server.address=127.0.0.1", "spring.datasource.url=jdbc:h2:mem:mcp_sdk;DB_CLOSE_DELAY=-1;CASE_INSENSITIVE_IDENTIFIERS=TRUE"})
class McpSdkIntegrationTest {
    @LocalServerPort int port;
    @Autowired InternalMcpTokenService tokens;
    @Autowired TokenService loginTokens;
    @Autowired OperationLogService operationLogs;

    @Test
    void realAgentBuildsWithoutCallingModel(@TempDir Path workspace) {
        var config = new DataRoomAgentConfiguration();
        var properties = new AgentProperties();
        properties.getModel().setApiKey("unused-test-key");
        ReflectionTestUtils.setField(config, "agentProperties", properties);
        ReflectionTestUtils.setField(config, "workspacePath", workspace);
        assertInstanceOf(HarnessAgent.class, ReflectionTestUtils.invokeMethod(config, "createAgent"));
    }

    @Test
    void anonymousRequestDeniedAndAuthenticatedSdkClientCanListAndCallTools() throws Exception {
        String base = "http://127.0.0.1:" + port;
        String path = "/dataRoom/mcp";
        var response = HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(base + path))
                .POST(HttpRequest.BodyPublishers.ofString("{}")).build(), HttpResponse.BodyHandlers.discarding());
        assertEquals(401, response.statusCode());
        assertNotNull(tokens.getRawToken());
        var transport = HttpClientStreamableHttpTransport.builder(base).endpoint(path)
                .customizeRequest(request -> request.header("Authorization", "Bearer " + tokens.getRawToken())).build();
        try (var client = McpClient.sync(transport).requestTimeout(Duration.ofSeconds(8)).build()) {
            assertEquals("dataroom-mcp-server", client.initialize().serverInfo().name());
            assertEquals(Set.of("listComponents", "getComponentConfig", "getPageConfig", "getVisualScreenPageConfig",
                    "insertResourceDirectory", "getDatasetDetail", "insertDataset", "updateDataset", "runDataset",
                    "listPages", "newPage", "updatePageConfig", "getPageDesignConfig"), client.listTools().tools().stream()
                    .map(McpSchema.Tool::name).collect(Collectors.toSet()));
            var result = client.callTool(new McpSchema.CallToolRequest("listComponents", Map.of()));
            assertEquals(false, result.isError());
            assertTrue(((McpSchema.TextContent) result.content().get(0)).text().contains("DrText"));
            var pages = client.callTool(new McpSchema.CallToolRequest("listPages", Map.of()));
            assertEquals(false, pages.isError(), "Shiro developer role must reach the proxied controller");
        }
        Awaitility.await().atMost(Duration.ofSeconds(5)).until(() -> operationLogs.lambdaQuery()
                .eq(OperationLogEntity::getRequestMethod, "MCP")
                .eq(OperationLogEntity::getOperatorId, "1")
                .eq(OperationLogEntity::getResultStatus, "SUCCESS").count() > 0);
    }

    @Test
    void authenticatedSharerCannotInvokeDeveloperTool() {
        String token = loginTokens.createToken("sharer");
        var transport = HttpClientStreamableHttpTransport.builder("http://127.0.0.1:" + port)
                .endpoint("/dataRoom/mcp").customizeRequest(request -> request.header("dataRoomToken", token)).build();
        try (var client = McpClient.sync(transport).requestTimeout(Duration.ofSeconds(8)).build()) {
            client.initialize();
            var result = client.callTool(new McpSchema.CallToolRequest("listPages", Map.of()));
            assertEquals(true, result.isError());
        }
    }

}
