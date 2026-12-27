package com.gccloud.gcpaas.dataroom.core.agent;

import com.gccloud.gcpaas.dataroom.core.constant.DataRoomRole;
import com.gccloud.gcpaas.dataroom.core.entity.AgentTaskEntity;
import com.gccloud.gcpaas.dataroom.core.exception.DataRoomException;
import io.agentscope.core.agui.model.AguiMessage;
import io.agentscope.core.agui.model.ImageInputContent;
import io.agentscope.core.agui.model.InputContent;
import io.agentscope.core.agui.model.InputContentDataSource;
import io.agentscope.core.agui.model.RunAgentInput;
import io.agentscope.core.agui.model.TextInputContent;
import io.agentscope.core.agui.runtime.AguiRequestBodyParser;
import lombok.RequiredArgsConstructor;
import org.apache.shiro.SecurityUtils;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/** 在请求线程完成鉴权，进入 AgentScope 前将本轮附件引用转换为原生图片块。 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "dataroom.agent", name = "enabled", havingValue = "true", matchIfMissing = true)
public class DataRoomAguiRequestBodyParser extends AguiRequestBodyParser {
    private final AgentTaskService tasks;
    private final AgentImageStorage images;

    @Override
    public RunAgentInput parse(String body) {
        RunAgentInput input = super.parse(body);
        if (input.hasMessages() && input.getMessages().stream().anyMatch(AguiMessage::hasBlocks)) {
            throw new DataRoomException("请通过对话附件上传图片");
        }
        Object attachments = input.getForwardedProp("attachmentIds");
        if (attachments == null) {
            return input;
        }
        SecurityUtils.getSubject().checkRole(DataRoomRole.DEVELOPER);
        images.requireVision();
        if (!(attachments instanceof List<?> ids) || ids.isEmpty() || ids.size() > AgentImageStorage.MAX_IMAGES
                || !input.hasMessages() || input.getMessages().size() != 1 || !input.getMessages().get(0).isUserMessage()) {
            throw new DataRoomException("参考图必须随本轮用户消息提交，每次最多 3 张");
        }
        AgentTaskEntity task = tasks.getOwnedByThreadId(input.getThreadId());
        AguiMessage message = input.getMessages().get(0);
        List<InputContent> blocks = new ArrayList<>();
        blocks.add(new TextInputContent(message.getTextContent()));
        for (Object item : ids) {
            if (!(item instanceof String id)) {
                throw new DataRoomException("无效的参考图编号");
            }
            String data = Base64.getEncoder().encodeToString(images.read(task, id));
            blocks.add(new ImageInputContent(new InputContentDataSource(data, AgentImageStorage.mimeType(id)), Map.of()));
        }
        return new RunAgentInput(input.getThreadId(), input.getRunId(), List.of(AguiMessage.userMessage(message.getId(), blocks)),
                input.getTools(), input.getContext(), input.getState(), input.getForwardedProps(), input.getResume());
    }
}
