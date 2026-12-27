package com.gccloud.gcpaas.core.component;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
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
    void realAgentBuildsWithoutCallingModel(@TempDir Path workspace) throws Exception {
        var config = new DataRoomAgentConfiguration();
        var properties = new AgentProperties();
        properties.getModel().setApiKey("unused-test-key");
        ReflectionTestUtils.setField(config, "agentProperties", properties);
        ReflectionTestUtils.setField(config, "workspacePath", workspace);
        ReflectionTestUtils.invokeMethod(config, "seedWorkspace");
        try (var agent = assertInstanceOf(HarnessAgent.class, ReflectionTestUtils.invokeMethod(config, "createAgent"))) {
            var skills = agent.getSkillRepositories().stream().filter(repo -> repo.skillExists("biz-component"))
                    .findFirst().orElseThrow();
            var skill = skills.getSkill("biz-component");
            assertEquals("biz-component", skill.getName());
            assertTrue(skill.getSkillContent().contains("updateBizComponent"));
        }
        Path file = workspace.resolve("skills/biz-component/SKILL.md");
        Files.writeString(file, "本地自定义技能");
        ReflectionTestUtils.invokeMethod(config, "seedWorkspace");
        assertEquals("本地自定义技能", Files.readString(file));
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
                    "listBizComponents", "getBizComponentDetail", "createBizComponent", "updateBizComponent",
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
    void bizComponentToolsSaveOnlyDraftsAndRejectStaleOrInvalidUpdates() {
        var transport = HttpClientStreamableHttpTransport.builder("http://127.0.0.1:" + port)
                .endpoint("/dataRoom/mcp").customizeRequest(request -> request.header("Authorization", "Bearer " + tokens.getRawToken())).build();
        try (var client = McpClient.sync(transport).requestTimeout(Duration.ofSeconds(8)).build()) {
            client.initialize();
            var config = Map.of("properties", List.of(Map.of("key", "align", "label", "对齐", "type", "select", "value", "left", "options", List.of("left", "right"))),
                    "fields", List.of(), "events", List.of(), "mock", List.of());
            var draft = Map.of("source", "<template><div>指标</div></template>", "config", config);
            String code = success(client.callTool(new McpSchema.CallToolRequest("createBizComponent",
                    Map.of("name", "指标卡", "parentCode", "root", "draft", draft)))).getString("data");
            assertNotNull(code);
            var catalog = success(client.callTool(new McpSchema.CallToolRequest("listBizComponents", Map.of()))).getJSONArray("data");
            assertTrue(catalog.toList(JSONObject.class).stream().anyMatch(item -> code.equals(item.getString("code")) && item.get("draft") == null));
            var read = new McpSchema.CallToolRequest("getBizComponentDetail", Map.of("code", code));
            var first = success(client.callTool(read)).getJSONObject("data");
            assertEquals(1, first.getIntValue("revision"));
            assertEquals(draft.get("source"), first.getJSONObject("draft").getString("source"));
            var options = List.of(Map.of("label", "左对齐", "value", "left"), Map.of("label", "右对齐", "value", "right"));
            var localized = Map.of("key", "align", "label", "对齐", "type", "select", "value", "left", "options", options);
            var changed = Map.of("source", "<template><div>订单</div></template>", "config",
                    Map.of("properties", List.of(localized), "fields", List.of(), "events", List.of(), "mock", List.of()));
            var update = new McpSchema.CallToolRequest("updateBizComponent", Map.of("code", code, "revision", 1, "draft", changed));
            assertEquals(code, success(client.callTool(update)).getString("data"));
            assertTrue(client.callTool(update).isError());
            assertTrue(client.callTool(new McpSchema.CallToolRequest("updateBizComponent",
                    Map.of("code", code, "revision", 2, "draft", changed, "publish", true))).isError());
            var invalidDefault = Map.of("key", "align", "label", "对齐", "type", "select", "value", "左对齐", "options", options);
            var invalid = Map.of("source", draft.get("source"), "config", Map.of("properties", List.of(invalidDefault),
                    "fields", List.of(), "events", List.of(), "mock", List.of()));
            assertTrue(client.callTool(new McpSchema.CallToolRequest("updateBizComponent",
                    Map.of("code", code, "revision", 2, "draft", invalid))).isError());
            var latest = success(client.callTool(read)).getJSONObject("data");
            assertEquals("指标卡", latest.getString("name"));
            assertEquals("root", latest.getString("parentCode"));
            assertEquals(2, latest.getIntValue("revision"));
            assertNull(latest.get("publishedRevision"));
            assertEquals(changed.get("source"), latest.getJSONObject("draft").getString("source"));
            assertEquals(localized, latest.getJSONObject("draft").getJSONObject("config").getJSONArray("properties").getJSONObject(0));
        }
    }

    private static JSONObject success(McpSchema.CallToolResult result) {
        String text = ((McpSchema.TextContent) result.content().get(0)).text();
        assertFalse(result.isError(), text);
        JSONObject response = JSON.parseObject(text);
        assertEquals(200, response.getIntValue("code"), text);
        return response;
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
            assertTrue(client.callTool(new McpSchema.CallToolRequest("listBizComponents", Map.of())).isError());
        }
    }

}
