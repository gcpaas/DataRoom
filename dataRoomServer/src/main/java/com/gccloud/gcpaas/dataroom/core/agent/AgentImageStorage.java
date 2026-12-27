package com.gccloud.gcpaas.dataroom.core.agent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gccloud.gcpaas.dataroom.core.constant.ResourceType;
import com.gccloud.gcpaas.dataroom.core.entity.AgentTaskEntity;
import com.gccloud.gcpaas.dataroom.core.entity.ResourceEntity;
import com.gccloud.gcpaas.dataroom.core.exception.DataRoomException;
import com.gccloud.gcpaas.dataroom.core.resources.storage.IResourceStorageService;
import com.gccloud.gcpaas.dataroom.core.resources.storage.ResourceFileVariant;
import com.gccloud.gcpaas.dataroom.core.resources.storage.ResourceStoreRequest;
import com.gccloud.gcpaas.dataroom.core.resources.storage.ResourceStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/** 复用素材存储后端，不创建可公开读取的素材记录。目录只取已鉴权任务的数据库主键。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AgentImageStorage {
    static final int MAX_IMAGES = 3;
    private static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final Pattern IMAGE_ID = Pattern.compile("[a-f0-9]{32}\\.(png|jpg)");
    private final IResourceStorageService storage;
    private final ObjectMapper mapper;
    private final AgentProperties properties;

    void requireVision() {
        if (!properties.getModel().isVisionEnabled()) {
            throw new DataRoomException("当前模型未开启图片识别，请配置支持图片输入的多模态模型");
        }
    }

    List<String> upload(AgentTaskEntity task, List<MultipartFile> files) {
        requireVision();
        if (files.isEmpty() || files.size() > MAX_IMAGES) {
            throw new DataRoomException("每次请上传 1 至 3 张图片");
        }
        List<String> ids = new ArrayList<>();
        try {
            for (MultipartFile file : files) {
                String id = UUID.randomUUID().toString().replace("-", "") + extension(file);
                ids.add(id);
                storage.store(ResourceStoreRequest.builder().file(file).objectKey(key(task, id))
                        .resourceType(ResourceType.IMAGE).build());
            }
            return ids;
        } catch (IOException | RuntimeException e) {
            log.error(ExceptionUtils.getStackTrace(e));
            ids.forEach(id -> delete(task, id));
            if (e instanceof DataRoomException failure) {
                throw failure;
            }
            throw new DataRoomException("参考图无效或上传失败");
        }
    }

    private String extension(MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new DataRoomException("图片不能为空且不能超过 5 MB");
        }
        try (InputStream in = file.getInputStream(); var stream = new MemoryCacheImageInputStream(in)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) {
                throw new DataRoomException("仅支持有效的 PNG、JPEG 图片");
            }
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName();
                String ext = "PNG".equalsIgnoreCase(format) ? ".png" : ".jpg";
                if (!("PNG".equalsIgnoreCase(format) || "JPEG".equalsIgnoreCase(format))
                        || !mimeType(ext).equalsIgnoreCase(file.getContentType())) {
                    throw new DataRoomException("图片格式与内容不符，仅支持 PNG、JPEG");
                }
                reader.setInput(stream, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > 8192 || height > 8192 || (long) width * height > 16_000_000) {
                    throw new DataRoomException("图片尺寸超限，单边最多 8192 像素，总计最多 1600 万像素");
                }
                reader.read(0).flush();
                return ext;
            } finally {
                reader.dispose();
            }
        }
    }

    byte[] read(AgentTaskEntity task, String id) {
        if (!IMAGE_ID.matcher(id).matches()) {
            throw new DataRoomException("无效的参考图编号");
        }
        ResourceEntity resource = new ResourceEntity();
        resource.setPath(key(task, id));
        try {
            ResourceStream resourceStream = storage.load(resource, ResourceFileVariant.MAIN);
            if (resourceStream != null) {
                try (InputStream input = resourceStream.getInputStream()) {
                    byte[] bytes = input.readNBytes(MAX_BYTES + 1);
                    if (bytes.length > 0 && bytes.length <= MAX_BYTES) {
                        return bytes;
                    }
                }
            }
        } catch (IOException e) {
            log.error(ExceptionUtils.getStackTrace(e));
        }
        throw new DataRoomException("参考图不可用，请重新上传", 404);
    }

    void deleteImages(AgentTaskEntity task) {
        if (task.getTranscript() == null) {
            return;
        }
        try {
            for (JsonNode message : mapper.readTree(task.getTranscript())) {
                for (JsonNode image : message.path("attachmentIds")) {
                    String id = image.asText();
                    if (IMAGE_ID.matcher(id).matches()) {
                        delete(task, id);
                    }
                }
            }
        } catch (IOException e) {
            log.error(ExceptionUtils.getStackTrace(e));
        }
    }

    private void delete(AgentTaskEntity task, String id) {
        try {
            storage.delete(key(task, id));
        } catch (IOException e) {
            log.error(ExceptionUtils.getStackTrace(e));
        }
    }

    private String key(AgentTaskEntity task, String id) {
        // 本地资源根目录同时映射到 /static/**，Spring 静态资源处理器拒绝 WEB-INF 路径。
        return "WEB-INF/agent-images/" + task.getId() + "/" + id;
    }

    static String mimeType(String id) {
        return id.endsWith(".png") ? "image/png" : "image/jpeg";
    }
}
