package com.gccloud.gcpaas.dataroom.core.agent;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gccloud.gcpaas.dataroom.core.config.DataRoomConfig;
import com.gccloud.gcpaas.dataroom.core.entity.AgentTaskEntity;
import com.gccloud.gcpaas.dataroom.core.exception.DataRoomException;
import com.gccloud.gcpaas.dataroom.core.resources.storage.LocalResourceStorageServiceImpl;
import io.agentscope.core.agui.converter.AguiMessageConverter;
import io.agentscope.extensions.model.dashscope.formatter.DashScopeChatFormatter;
import io.agentscope.extensions.model.openai.dto.OpenAIContentPart;
import io.agentscope.extensions.model.openai.formatter.OpenAIChatFormatter;
import org.apache.shiro.subject.Subject;
import org.apache.shiro.util.ThreadContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.servlet.resource.ResourceHandlerUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AgentImageTest {
    private static final String REQUEST = """
            {"threadId":"thread","runId":"run","tools":[],"state":{},"context":[],
             "messages":[{"role":"user","id":"msg","content":"复刻"}],"forwardedProps":%s}
            """;
    @TempDir Path directory;
    private final AgentProperties properties = new AgentProperties();
    private final AgentTaskEntity task = new AgentTaskEntity();
    private final AgentTaskService tasks = mock(AgentTaskService.class);
    private AgentImageStorage images;
    private DataRoomAguiRequestBodyParser parser;

    @BeforeEach
    void setup() {
        ThreadContext.bind(mock(Subject.class));
        task.setId("task");
        when(tasks.getOwnedByThreadId("thread")).thenReturn(task);
        properties.getModel().setVisionEnabled(true);
        DataRoomConfig config = new DataRoomConfig();
        config.getResource().setBasePath(directory.toString());
        config.getResource().setUrlPrefix("/files/");
        var storage = new LocalResourceStorageServiceImpl();
        ReflectionTestUtils.setField(storage, "dataRoomConfig", config);
        images = new AgentImageStorage(storage, new ObjectMapper(), properties);
        parser = new DataRoomAguiRequestBodyParser(tasks, images);
    }

    @AfterEach
    void cleanup() {
        ThreadContext.unbindSubject();
    }

    @Test
    void preservesTextAndImageOrderThroughModelFormatterAndCleansUp() throws Exception {
        var png = image("png");
        var jpeg = image("jpeg");
        var ids = images.upload(task, List.of(png, jpeg));
        String refs = "{\"attachmentIds\":" + new ObjectMapper().writeValueAsString(ids) + "}";
        var input = parser.parse(REQUEST.formatted(refs));
        var msg = new AguiMessageConverter().toMsg(input.getMessages().get(0));
        var content = (List<?>) new OpenAIChatFormatter().format(List.of(msg)).get(0).getContent();
        assertEquals(3, content.size());
        assertEquals("复刻", ((OpenAIContentPart) content.get(0)).getText());
        assertEquals("data:image/png;base64," + Base64.getEncoder().encodeToString(png.getBytes()),
                ((OpenAIContentPart) content.get(1)).getImageUrl().getUrl());
        assertEquals("data:image/jpeg;base64," + Base64.getEncoder().encodeToString(jpeg.getBytes()),
                ((OpenAIContentPart) content.get(2)).getImageUrl().getUrl());
        var parts = new DashScopeChatFormatter().formatMultiModal(List.of(msg)).get(0).getContentAsList();
        assertEquals("复刻", parts.get(0).getText());
        assertEquals(((OpenAIContentPart) content.get(1)).getImageUrl().getUrl(), parts.get(1).getImage());
        assertEquals(((OpenAIContentPart) content.get(2)).getImageUrl().getUrl(), parts.get(2).getImage());
        AgentTaskEntity other = new AgentTaskEntity();
        other.setId("other");
        assertThrows(DataRoomException.class, () -> images.read(other, ids.get(0)));
        task.setTranscript("[" + refs + "]");
        images.deleteImages(task);
        assertThrows(DataRoomException.class, () -> images.read(task, ids.get(0)));
    }

    @Test
    void localImagesAreNotPublicStaticFiles() throws IOException {
        images.upload(task, List.of(image("png")));
        try (var paths = Files.walk(directory)) {
            Path stored = paths.filter(Files::isRegularFile).findFirst().orElseThrow();
            assertTrue(ResourceHandlerUtils.shouldIgnoreInputPath(directory.relativize(stored).toString()));
        }
    }

    @Test
    void textRemainsAvailableWhenVisionIsDisabled() throws IOException {
        properties.getModel().setVisionEnabled(false);
        assertEquals("复刻", parser.parse(REQUEST.formatted("{}")).getMessages().get(0).getTextContent());
        var file = image("png");
        assertThrows(DataRoomException.class, () -> images.upload(task, List.of(file)));
        assertThrows(DataRoomException.class, () -> parser.parse(REQUEST.formatted("{\"attachmentIds\":[\"id\"]}")));
        verifyNoInteractions(tasks);
    }

    @Test
    void rejectsBadFilesAndRollsBackPartialUpload() throws IOException {
        var file = image("png");
        var fake = new MockMultipartFile("file", "test.png", "image/png", new byte[]{1});
        assertThrows(DataRoomException.class, () -> images.upload(task, List.of(file, fake)));
        assertThrows(DataRoomException.class, () -> images.upload(task, List.of(file, file, file, file)));
        assertThrows(DataRoomException.class, () -> images.read(task, "../secret"));
        try (var paths = Files.walk(directory)) {
            assertTrue(paths.noneMatch(Files::isRegularFile));
        }
    }

    @Test
    void rejectsUntrustedImageSourcesAndInvalidReferences() {
        String direct = REQUEST.formatted("{}").replace("\"复刻\"", """
                [{"type":"image","source":{"type":"url","value":"https://example.org/image.png"}}]
                """);
        assertThrows(DataRoomException.class, () -> parser.parse(direct));
        assertThrows(DataRoomException.class, () -> parser.parse(REQUEST.formatted("{\"attachmentIds\":[42]}")));
    }

    private MockMultipartFile image(String format) throws IOException {
        var buffer = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), format, buffer);
        return new MockMultipartFile("file", "file." + format, "image/" + format, buffer.toByteArray());
    }
}
