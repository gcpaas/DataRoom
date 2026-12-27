package com.gccloud.gcpaas.dataroom.core.bizcomponent.service;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONWriter;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.gccloud.gcpaas.dataroom.core.bizcomponent.BizComponentDefinition;
import com.gccloud.gcpaas.dataroom.core.bizcomponent.BizComponentSaveDto;
import com.gccloud.gcpaas.dataroom.core.constant.DataRoomRole;
import com.gccloud.gcpaas.dataroom.core.constant.PageStatus;
import com.gccloud.gcpaas.dataroom.core.entity.BizComponentEntity;
import com.gccloud.gcpaas.dataroom.core.entity.PageStageEntity;
import com.gccloud.gcpaas.dataroom.core.exception.DataRoomException;
import com.gccloud.gcpaas.dataroom.core.mapper.BizComponentMapper;
import com.gccloud.gcpaas.dataroom.core.mapper.PageStageMapper;
import com.gccloud.gcpaas.dataroom.core.page.service.PageShareService;
import com.gccloud.gcpaas.dataroom.core.shiro.LoginUser;
import com.gccloud.gcpaas.dataroom.core.util.CodeWorker;
import com.gccloud.gcpaas.dataroom.core.util.LoginUserUtils;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class BizComponentService {
    private final BizComponentMapper mapper;
    private final PageStageMapper stages;
    private final PageShareService shares;

    private LoginUser user() {
        LoginUser user = LoginUserUtils.getCurrentUser();
        if (user == null) throw new DataRoomException("请先登录", 401);
        return user;
    }

    private String tenant() {
        return StringUtils.defaultIfBlank(user().getTenantCode(), "default");
    }

    public List<BizComponentEntity> catalog() {
        return mapper.selectList(Wrappers.<BizComponentEntity>lambdaQuery()
                .select(BizComponentEntity::getCode, BizComponentEntity::getName, BizComponentEntity::getKind,
                        BizComponentEntity::getParentCode, BizComponentEntity::getThumbnail, BizComponentEntity::getRevision,
                        BizComponentEntity::getPublishedRevision, BizComponentEntity::getUpdateDate)
                .eq(BizComponentEntity::getTenantCode, tenant())
                .orderByDesc(BizComponentEntity::getKind, BizComponentEntity::getUpdateDate, BizComponentEntity::getId));
    }

    public BizComponentEntity detail(String code) {
        BizComponentEntity item = mapper.selectOne(Wrappers.<BizComponentEntity>lambdaQuery()
                .eq(BizComponentEntity::getTenantCode, tenant()).eq(BizComponentEntity::getCode, code));
        if (item == null) throw new DataRoomException("组件或目录不存在");
        return item;
    }

    public BizComponentDefinition runtime(String code, String pageCode) {
        LoginUser current = user();
        String scope = tenant();
        if (!current.getRoleCodeList().contains(DataRoomRole.DEVELOPER)) {
            shares.assertShareAccessToPage(current, pageCode, PageStatus.PUBLISHED);
            if (StringUtils.isBlank(pageCode)) throw new DataRoomException("缺少页面编码");
            PageStageEntity stage = stages.selectOne(Wrappers.<PageStageEntity>lambdaQuery()
                    .eq(PageStageEntity::getPageCode, pageCode).eq(PageStageEntity::getPageStatus, PageStatus.PUBLISHED));
            if (stage == null || stage.getPageConfig() == null || !references(stage.getPageConfig().getChartList(), code)) {
                throw new DataRoomException("页面未引用此组件");
            }
            scope = StringUtils.defaultIfBlank(stage.getTenantCode(), "default");
            boolean shared = current.getExtProps() != null && Boolean.TRUE.equals(current.getExtProps().get(PageShareService.SHARE_EXT_FLAG));
            if (!shared && !scope.equals(tenant())) throw new DataRoomException("页面不存在");
        }
        BizComponentEntity item = mapper.selectOne(Wrappers.<BizComponentEntity>lambdaQuery()
                .select(BizComponentEntity::getPublished).eq(BizComponentEntity::getCode, code)
                .eq(BizComponentEntity::getTenantCode, scope).isNotNull(BizComponentEntity::getPublishedRevision));
        if (item == null) throw new DataRoomException("业务组件不存在或未发布");
        return item.getPublished();
    }

    static boolean references(JSONArray charts, String code) {
        if (charts == null) return false;
        for (int i = 0; i < charts.size(); i++) {
            JSONObject chart = charts.getJSONObject(i);
            if (chart == null) continue;
            JSONObject props = chart.getJSONObject("props");
            if ("DrBizComponent".equals(chart.getString("type")) && props != null
                    && code.equals(props.getString("bizComponentCode"))) return true;
            if (references(chart.getJSONArray("children"), code)) return true;
        }
        return false;
    }

    private void validateParent(String parent, String code) {
        Set<String> visited = new HashSet<>();
        while (!"root".equals(parent)) {
            if (StringUtils.isBlank(parent) || parent.equals(code) || !visited.add(parent)) {
                throw new DataRoomException("不能移动到自身或子目录");
            }
            BizComponentEntity folder = detail(parent);
            if (!"directory".equals(folder.getKind())) throw new DataRoomException("目标不是目录");
            parent = folder.getParentCode();
        }
    }

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.SERIALIZABLE)
    public String save(BizComponentSaveDto dto) {
        if (StringUtils.isBlank(dto.name()) || dto.name().length() > 100 ||
                !("component".equals(dto.kind()) || "directory".equals(dto.kind()))) {
            throw new DataRoomException("名称或类型无效");
        }
        if (StringUtils.isNotBlank(dto.thumbnail()) && !dto.thumbnail().matches("/dataRoom/resource/file/[\\w-]{1,100}")) {
            throw new DataRoomException("封面地址无效");
        }
        validateParent(dto.parentCode(), dto.code());
        boolean create = StringUtils.isBlank(dto.code());
        BizComponentEntity item = new BizComponentEntity();
        item.setName(dto.name().trim());
        item.setThumbnail(dto.thumbnail());
        item.setParentCode(dto.parentCode());
        if (create) {
            item.setCode(CodeWorker.generateCode("BIZ"));
            item.setTenantCode(tenant());
            item.setKind(dto.kind());
            item.setRevision(1);
        } else {
            BizComponentEntity old = detail(dto.code());
            if (!old.getKind().equals(dto.kind()) || !Objects.equals(old.getRevision(), dto.revision())) {
                throw new DataRoomException("组件已变更，请重新加载");
            }
            item.setRevision(old.getRevision() + 1);
        }
        BizComponentDefinition draft = dto.draft();
        if (dto.publish() && draft == null) throw new DataRoomException("缺少发布内容");
        if (draft != null) {
            if (!"component".equals(dto.kind()) || draft.source() == null || draft.config() == null
                    || JSON.toJSONBytes(draft, JSONWriter.Feature.WriteNulls).length > 1024 * 1024) {
                throw new DataRoomException("组件定义格式无效或超过 1 MiB");
            }
            for (String key : List.of("properties", "fields", "events", "mock")) {
                if (!(draft.config().get(key) instanceof List<?> values) || values.size() > ("mock".equals(key) ? 1000 : 100)) {
                    throw new DataRoomException("组件配置无效：" + key);
                }
            }
            item.setDraft(draft);
            if (dto.publish()) {
                if (draft.source().isBlank()) throw new DataRoomException("源码不能为空");
                item.setPublished(draft);
                item.setPublishedRevision(item.getRevision());
            }
        }
        int count = create ? mapper.insert(item) : mapper.update(item, Wrappers.<BizComponentEntity>lambdaUpdate()
                .eq(BizComponentEntity::getCode, dto.code()).eq(BizComponentEntity::getTenantCode, tenant())
                .eq(BizComponentEntity::getRevision, dto.revision()));
        if (count != 1) throw new DataRoomException("保存冲突，请重新加载");
        return create ? item.getCode() : dto.code();
    }

    @Transactional(rollbackFor = Exception.class, isolation = Isolation.SERIALIZABLE)
    public void delete(String code) {
        BizComponentEntity item = detail(code);
        if ("directory".equals(item.getKind())) {
            if (mapper.exists(Wrappers.<BizComponentEntity>lambdaQuery().eq(BizComponentEntity::getTenantCode, tenant())
                    .eq(BizComponentEntity::getParentCode, code))) throw new DataRoomException("请先清空目录");
        } else if (stages.exists(Wrappers.<PageStageEntity>lambdaQuery()
                .and(w -> w.eq(PageStageEntity::getTenantCode, tenant())
                        .or("default".equals(tenant()), legacy -> legacy.isNull(PageStageEntity::getTenantCode).or().eq(PageStageEntity::getTenantCode, "")))
                .in(PageStageEntity::getPageStatus, PageStatus.DESIGN, PageStatus.PUBLISHED, PageStatus.PREVIEW)
                .like(PageStageEntity::getPageConfig, code))) {
            throw new DataRoomException("组件仍被页面引用，不能删除");
        }
        if (mapper.delete(Wrappers.<BizComponentEntity>lambdaQuery().eq(BizComponentEntity::getId, item.getId())
                .eq(BizComponentEntity::getTenantCode, tenant()).eq(BizComponentEntity::getRevision, item.getRevision())) != 1) {
            throw new DataRoomException("删除冲突，请重试");
        }
    }
}
