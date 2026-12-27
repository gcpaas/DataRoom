package com.gccloud.gcpaas.dataroom.core.bizcomponent;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.gccloud.gcpaas.dataroom.core.bizcomponent.service.BizComponentService;
import com.gccloud.gcpaas.dataroom.core.constant.PageStatus;
import com.gccloud.gcpaas.dataroom.core.entity.PageStageEntity;
import com.gccloud.gcpaas.dataroom.core.exception.DataRoomException;
import com.gccloud.gcpaas.dataroom.core.mapper.BizComponentMapper;
import com.gccloud.gcpaas.dataroom.core.mapper.PageStageMapper;
import com.gccloud.gcpaas.dataroom.core.page.bean.PageConfig;
import com.gccloud.gcpaas.dataroom.core.page.service.PageShareService;
import com.gccloud.gcpaas.dataroom.core.shiro.LoginUser;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.apache.shiro.subject.Subject;
import org.apache.shiro.util.ThreadContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BizComponentServiceTest {
    private static final String API = "/dataRoom/bizComponent";
    private final LoginUser user = new LoginUser();
    private SqlSession session;
    private BizComponentService service;

    @BeforeEach
    void setup() throws Exception {
        user.setTenantCode("tenant1");
        user.setRole("developer,sharer");
        Subject subject = mock(Subject.class);
        when(subject.getPrincipal()).thenReturn(user);
        ThreadContext.bind(subject);
        var db = new UnpooledDataSource("org.h2.Driver", "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL", "sa", "");
        var config = new MybatisConfiguration(new Environment("test", new JdbcTransactionFactory(), db));
        config.addMapper(BizComponentMapper.class);
        config.addMapper(PageStageMapper.class);
        session = new MybatisSqlSessionFactoryBuilder().build(config).openSession(true);
        String sql = new ClassPathResource("h2/dataroom_h2.all.sql").getContentAsString(StandardCharsets.UTF_8);
        try (var statement = session.getConnection().createStatement()) {
            int start = sql.indexOf("CREATE TABLE IF NOT EXISTS dr_page_stage");
            statement.execute(sql.substring(start, sql.indexOf(';', start)));
            String schema = sql.substring(sql.indexOf("CREATE TABLE IF NOT EXISTS dr_biz_component"));
            statement.execute(schema);
            statement.execute(schema);
        }
        service = new BizComponentService(session.getMapper(BizComponentMapper.class), session.getMapper(PageStageMapper.class),
                mock(PageShareService.class, CALLS_REAL_METHODS));
    }

    @AfterEach
    void close() {
        ThreadContext.unbindSubject();
        if (session != null) session.close();
    }

    private BizComponentSaveDto component(String code, int revision, String text, boolean publish) {
        var draft = new BizComponentDefinition("<template>" + text + "</template>", Map.of(
                "properties", List.of(), "fields", List.of(), "events", List.of(), "mock", List.of()));
        return new BizComponentSaveDto(code, "业务卡片", "component", "root", "/dataRoom/resource/file/123", revision, draft, publish);
    }

    private String saveJson(MockMvc mvc, String body) throws Exception {
        var response = mvc.perform(post(API + "/save").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").isNotEmpty()).andReturn().getResponse();
        return JSON.parseObject(response.getContentAsByteArray()).getString("data");
    }

    @Test
    void createsAndEditsDirectoryAndComponentThroughMvc() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new BizComponentController(service)).build();
        String directory = saveJson(mvc, """
                {"name":"一级","kind":"directory","parentCode":"root","publish":false}
                """);
        assertEquals(directory, saveJson(mvc, """
                {"code":"%s","name":"图表","kind":"directory","parentCode":"root","revision":1,"publish":false}
                """.formatted(directory)));
        String code = saveJson(mvc, """
                {"name":"新组件","kind":"component","parentCode":"%s","publish":false}
                """.formatted(directory));
        mvc.perform(get(API + "/list")).andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("图表"))
                .andExpect(jsonPath("$.data[0].revision").value(2))
                .andExpect(jsonPath("$.data[1].parentCode").value(directory));
        String draft = """
                {"source":"<template>业务卡片</template>","config":{
                  "properties":[{"key":"show","label":"显示","type":"switch","value":false}],
                  "fields":[],"events":[],"mock":[{"count":0,"title":""}]}}
                """;
        assertEquals(code, saveJson(mvc, """
                {"code":"%s","name":"卡片","kind":"component","parentCode":"%s","revision":1,"draft":%s,"publish":true}
                """.formatted(code, directory, draft)));
        assertEquals(code, saveJson(mvc, """
                {"code":"%s","name":"业务卡片","kind":"component","parentCode":"root","revision":2,"publish":false}
                """.formatted(code)));
        var detail = mvc.perform(get(API + "/detail/{code}", code)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("业务卡片"))
                .andExpect(jsonPath("$.data.parentCode").value("root"))
                .andExpect(jsonPath("$.data.revision").value(3))
                .andExpect(jsonPath("$.data.publishedRevision").value(2)).andReturn().getResponse();
        var item = JSON.parseObject(detail.getContentAsByteArray()).getJSONObject("data");
        assertEquals(JSON.parseObject(draft), item.getJSONObject("draft"));
        assertEquals(JSON.parseObject(draft), item.getJSONObject("published"));
        var runtime = mvc.perform(get(API + "/runtime/{code}", code)).andExpect(status().isOk()).andReturn().getResponse();
        assertEquals(JSON.parseObject(draft), JSON.parseObject(runtime.getContentAsByteArray()).getJSONObject("data"));
    }

    @Test
    void rejectsMalformedAndOversizedDraftsBeforeWriting() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new BizComponentController(service)).build();
        mvc.perform(post(API + "/save").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"组件","kind":"component","parentCode":"root","draft":{"source":"test","config":[]}}
                """)).andExpect(status().isBadRequest());
        var invalid = new BizComponentDefinition("test", Map.of(
                "properties", List.of(), "fields", List.of(), "events", List.of(), "mock", Map.of()));
        var dto = new BizComponentSaveDto(null, "组件", "component", "root", null, null, invalid, false);
        assertThrows(DataRoomException.class, () -> service.save(dto));
        var oversized = component(null, 0, "中".repeat(350_000), false);
        assertThrows(DataRoomException.class, () -> service.save(oversized));
        assertTrue(service.catalog().isEmpty());
    }

    @Test
    void savesOnlyPublishedChangesToRuntime() {
        var first = component(null, 0, "第一版", false);
        String code = service.save(first);
        assertThrows(DataRoomException.class, () -> service.runtime(code, null));
        var released = component(code, 1, "对外版本", true);
        service.save(released);
        assertThrows(DataRoomException.class, () -> service.save(released));
        var next = component(code, 2, "新草稿", false);
        service.save(next);
        assertEquals(next.draft(), service.detail(code).getDraft());
        assertEquals(released.draft(), service.runtime(code, null));
        assertEquals(2, service.detail(code).getPublishedRevision());
        assertNull(service.catalog().get(0).getDraft());
        assertEquals(first.thumbnail(), service.catalog().get(0).getThumbnail());
        user.setTenantCode("tenant2");
        assertTrue(service.catalog().isEmpty());
        assertThrows(DataRoomException.class, () -> service.detail(code));
        assertThrows(DataRoomException.class, () -> service.runtime(code, null));
    }

    @Test
    void preventsCyclesAndNonEmptyDirectoryDeletion() {
        String parent = service.save(new BizComponentSaveDto(null, "一级", "directory", "root", null, null, null, false));
        String child = service.save(new BizComponentSaveDto(null, "二级", "directory", parent, null, null, null, false));
        assertThrows(DataRoomException.class, () -> service.save(new BizComponentSaveDto(parent, "一级", "directory", child, null, 1, null, false)));
        assertThrows(DataRoomException.class, () -> service.delete(parent));
        service.delete(child);
        service.delete(parent);
        assertTrue(service.catalog().isEmpty());
    }

    @Test
    void restrictsShareToReferencedComponentsAndProtectsReferencedDefinitions() {
        var dto = component(null, 0, "已发布", true);
        String code = service.save(dto);
        String other = service.save(dto);
        var stage = new PageStageEntity();
        stage.setPageCode("screen");
        stage.setPageStatus(PageStatus.PUBLISHED);
        stage.setTenantCode(user.getTenantCode());
        var page = new PageConfig();
        page.setChartList(JSONArray.parseArray("""
                [{"children":[{"type":"DrBizComponent","props":{"bizComponentCode":"%s"}}]}]
                """.formatted(code)));
        stage.setPageConfig(page);
        session.getMapper(PageStageMapper.class).insert(stage);
        assertThrows(DataRoomException.class, () -> service.delete(code));
        user.setRole("sharer");
        user.setTenantCode(null);
        user.setExtProps(Map.of("other", true));
        assertThrows(DataRoomException.class, () -> service.runtime(code, "screen"));
        user.setExtProps(Map.of(PageShareService.SHARE_EXT_FLAG, true, PageShareService.SHARE_EXT_PAGE_CODE, "screen"));
        assertEquals(dto.draft(), service.runtime(code, "screen"));
        assertThrows(DataRoomException.class, () -> service.runtime(other, "screen"));
        assertThrows(DataRoomException.class, () -> service.runtime(code, "another"));
    }
}
