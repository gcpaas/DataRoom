package com.gccloud.gcpaas.dataroom.core.dataset;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.gccloud.gcpaas.dataroom.core.bean.Resp;
import com.gccloud.gcpaas.dataroom.core.bean.KeyVal;
import com.gccloud.gcpaas.dataroom.core.constant.DataRoomConstant;
import com.gccloud.gcpaas.dataroom.core.constant.DataRoomRole;
import com.gccloud.gcpaas.dataroom.core.dataset.bean.DatasetOutputParam;
import com.gccloud.gcpaas.dataroom.core.dataset.bean.HttpDataset;
import com.gccloud.gcpaas.dataroom.core.dataset.service.AbstractDatasetService;
import com.gccloud.gcpaas.dataroom.core.dataset.service.DatasetServiceFactory;
import com.gccloud.gcpaas.dataroom.core.entity.DatasetEntity;
import com.gccloud.gcpaas.dataroom.core.exception.DataRoomException;
import com.gccloud.gcpaas.dataroom.core.mapper.DatasetMapper;
import com.gccloud.gcpaas.dataroom.core.util.CodeWorker;
import com.gccloud.gcpaas.dataroom.core.util.CryptoService;
import com.gccloud.gcpaas.dataroom.core.util.TypeUtils;
import com.github.xiaoymin.knife4j.annotations.ApiSort;
import com.google.common.collect.Lists;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.shiro.authz.annotation.RequiresRoles;
import io.agentscope.core.tool.Tool;
import org.springframework.stereotype.Controller;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 数据集
 */
@Slf4j
@Tag(name = "数据集", description = "管理数据集配置，并提供数据集执行、预览及字段信息查询能力。")
@ApiSort(value = 200)
@RestController
@Controller
@RequestMapping("/dataRoom/dataset")

public class DatasetController {

    @Resource
    private DatasetMapper datasetMapper;
    @Resource
    private DatasetServiceFactory datasetServiceFactory;
    @Resource
    private CryptoService cryptoService;

    @GetMapping("/list")
    @RequiresRoles(value = DataRoomRole.DEVELOPER)
    @Operation(summary = "列表查询", description = "根据名称查询")
    @Parameters({
            @Parameter(name = "name", description = "数据集名称", in = ParameterIn.QUERY),
            @Parameter(name = "parentCode", description = "目录编码", in = ParameterIn.QUERY)
    })
    public Resp<List<DatasetEntity>> list(@RequestParam(name = "name", required = false) String name, @RequestParam(name = "parentCode", required = false) String parentCode) {
        LambdaQueryWrapper<DatasetEntity> queryWrapper = new LambdaQueryWrapper<>();
        // 排除的字段
        List<String> excludeFields = Lists.newArrayList("dataset", "inputList", "outputList");
        queryWrapper.select(DatasetEntity.class, tableFieldInfo -> {
            if (excludeFields.contains(tableFieldInfo.getProperty())) {
                return false;
            }
            return true;
        });
        queryWrapper.eq(StringUtils.isNotBlank(parentCode), DatasetEntity::getParentCode, parentCode);
        queryWrapper.like(StringUtils.isNotBlank(name), DatasetEntity::getName, name);
        queryWrapper.orderByAsc(DatasetEntity::getName);
        List<DatasetEntity> list = datasetMapper.selectList(queryWrapper);
        return Resp.success(list);
    }

    @GetMapping("/detail/{code}")
    @RequiresRoles(value = DataRoomRole.DEVELOPER)
    @Tool(name = "getDatasetDetail", description = "根据数据集编码查询数据集详情。参数code为数据集编码；" +
            "返回数据集完整配置，包含id、code、name、datasetType、dataset数据集配置、入参列表inputList、出参列表outputList；" +
            "outputList中的字段名可作为组件dataset.fields字段绑定的value；修改数据集前建议先调用此工具获取现有配置")
    @Operation(summary = "详情", description = "根据编码查询")
    @Parameters({@Parameter(name = "code", description = "数据集编码", in = ParameterIn.PATH)})
    public Resp<DatasetEntity> detail(@PathVariable("code") String code) {
        DatasetEntity datasetEntity = datasetMapper.getByCode(code);
        desensitizeHttpDatasetHeaders(datasetEntity);
        return Resp.success(datasetEntity);
    }

    @PostMapping("/insert")
    @RequiresRoles(value = DataRoomRole.DEVELOPER)
    @Tool(name = "insertDataset", description = "新增数据集或目录。参数datasetEntity为配置：name为名称；" +
            "datasetType为类型，创建目录传directory，新增JSON数据集传json；parentCode为所属目录编码，根级传root；" +
            "创建目录只需name、datasetType=directory、parentCode，如{name:\"目录名\",datasetType:\"directory\",parentCode:\"root\"}；" +
            "新增JSON数据集还需传dataset为数据集具体配置，如{\"datasetType\":\"json\",\"json\":\"数据JSON数组文本\"}；" +
            "返回数据集或目录编码code（响应data字段），不是ID；目录编码可用于子节点parentCode；" +
            "数据集编码可用于详情查询、执行数据集和组件绑定；需要ID时可用此编码调用getDatasetDetail获取")
    @Operation(summary = "新增数据集或目录", description = "新增数据集或目录，响应data返回生成的编码code，不是主键ID")
    public Resp<String> insert(@RequestBody DatasetEntity datasetEntity) {
        protectHttpDatasetHeaders(datasetEntity);
        datasetEntity.setCode(CodeWorker.generateCode(DataRoomConstant.Dataset.CODE_PREFIX));
        if (datasetMapper.insert(datasetEntity) != 1) {
            throw new DataRoomException("新增数据集或目录失败");
        }
        return Resp.success(datasetEntity.getCode());
    }

    @PostMapping("/update")
    @RequiresRoles(value = DataRoomRole.DEVELOPER)
    @Tool(name = "updateDataset", description = "修改数据集或目录。参数datasetEntity为修改后的配置：" +
            "code为数据集或目录编码，必传，按code更新，不需要传入ID，传入的ID会被忽略；code仅用于定位，不可修改；" +
            "name、datasetType、dataset等其余字段含义同insertDataset；返回数据集或目录编码code（响应data字段），不是ID")
    @Operation(summary = "更新数据集或目录", description = "按code更新数据集或目录，无需传入ID，响应data返回数据库原有编码code，不是主键ID；code不可修改")
    public Resp<String> update(@RequestBody DatasetEntity datasetEntity) {
        Assert.hasText(datasetEntity.getCode(), "数据集或目录编码不能为空");
        LambdaQueryWrapper<DatasetEntity> queryWrapper = new LambdaQueryWrapper<>();
        queryWrapper.eq(DatasetEntity::getCode, datasetEntity.getCode());
        DatasetEntity dbEntity = datasetMapper.selectOne(queryWrapper);
        if (dbEntity == null) {
            throw new DataRoomException("数据集或目录不存在");
        }
        // 更新目标仅由 code 决定，不信任调用方携带的主键。
        datasetEntity.setId(dbEntity.getId());
        datasetEntity.setCode(dbEntity.getCode());
        preserveHttpDatasetHeaderSensitive(datasetEntity, dbEntity);
        protectHttpDatasetHeaders(datasetEntity);
        datasetEntity.setUpdateDate(new Date());
        if (datasetMapper.updateById(datasetEntity) != 1) {
            throw new DataRoomException("更新数据集或目录失败");
        }
        return Resp.success(dbEntity.getCode());
    }

    @PostMapping("/delete/{code}")
    @RequiresRoles(value = DataRoomRole.DEVELOPER)
    @Operation(summary = "删除", description = "根据编码删除数据集")
    @Parameters({@Parameter(name = "code", description = "数据集编码", in = ParameterIn.PATH)})
    public Resp<Void> delete(@PathVariable("code") String code) {
        datasetMapper.deleteByCode(code);
        return Resp.success(null);
    }

    @PostMapping("/run")
    @RequiresRoles(value = DataRoomRole.SHARER)
    @Operation(summary = "执行", description = "执行数据集")
    @Tool(name = "runDataset", description = "执行DataRoom数据集。参数datasetCode为数据集编码，inputParam为数据集入参键值对；返回数据集执行结果、输出字段和执行状态；输出字段名可作为组件dataset.fields字段绑定的value。")
    
    public Resp<DatasetRunResponse> run(@RequestBody DatasetRunRequest datasetRunRequest) {
        DatasetEntity datasetEntity = datasetMapper.getByCode(datasetRunRequest.getDatasetCode());
        Assert.isTrue(datasetEntity != null, "数据集不存在");
        AbstractDatasetService dataSetService = datasetServiceFactory.getDatasetService(datasetEntity.getDatasetType().getType());
        DatasetRunResponse datasetRunResponse = dataSetService.run(datasetRunRequest, datasetEntity);
        return Resp.success(datasetRunResponse);
    }

    @PostMapping("/run/test")
    @RequiresRoles(value = DataRoomRole.DEVELOPER)
    @Operation(summary = "测试执行", description = "测试数据集")
    
    public Resp<DatasetRunResponse> runTest(@RequestBody DatasetTestRequest datasetTestRequest) {
        log.info("入参 {}", datasetTestRequest.getInputParam());
        DatasetEntity datasetEntity = datasetTestRequest.getDataset();
        Assert.isTrue(datasetEntity != null, "数据集不存在");
        AbstractDatasetService dataSetService = datasetServiceFactory.getDatasetService(datasetEntity.getDatasetType().getType());
        DatasetRunRequest datasetRunRequest = new DatasetRunRequest();
        datasetRunRequest.setInputParam(datasetTestRequest.getInputParam());
        DatasetRunResponse datasetRunResponse = dataSetService.run(datasetRunRequest, datasetEntity);
        Object data = datasetRunResponse.getData();
        if (data == null) {
            throw new DataRoomException("数据集执行结果为空");
        }
        if (!(data instanceof List)) {
            List<Object> list = new ArrayList<>();
            list.add(data);
            data = list;
        }
        // 自动解析字段说明
        List<DatasetOutputParam> outputParamList = new ArrayList<>();
        if (data instanceof List list) {
            if (list.size() == 0) {
                throw new DataRoomException("数据集执行结果为空");
            }
            Object firstObj = list.get(0);
            if (firstObj instanceof Map firstMapObj) {
                for (Object key : firstMapObj.keySet()) {
                    DatasetOutputParam outputParam = new DatasetOutputParam();
                    outputParam.setName(key.toString());
                    outputParam.setDesc(key.toString());
                    Object val = firstMapObj.get(key);
                    outputParam.setType(TypeUtils.parseType(val));
                    outputParamList.add(outputParam);
                }
            }
        }
        datasetRunResponse.setOutputList(outputParamList);
        datasetRunResponse.setData(data);
        return Resp.success(datasetRunResponse);
    }

    private void desensitizeHttpDatasetHeaders(DatasetEntity datasetEntity) {
        if (datasetEntity == null || !(datasetEntity.getDataset() instanceof HttpDataset httpDataset)) {
            return;
        }
        List<KeyVal> headerList = httpDataset.getHeaderList();
        if (headerList == null) {
            return;
        }
        for (KeyVal header : headerList) {
            if (header != null && Boolean.TRUE.equals(header.getEncrypted()) && StringUtils.isNotBlank(header.getVal())) {
                header.setVal("******");
            }
        }
    }

    private void protectHttpDatasetHeaders(DatasetEntity datasetEntity) {
        if (datasetEntity != null && datasetEntity.getDataset() instanceof HttpDataset httpDataset) {
            cryptoService.protectHttpHeaders(httpDataset.getHeaderList());
        }
    }

    private void preserveHttpDatasetHeaderSensitive(DatasetEntity datasetEntity, DatasetEntity dbEntity) {
        if (datasetEntity == null || !(datasetEntity.getDataset() instanceof HttpDataset updateDataset)) {
            return;
        }
        if (dbEntity == null || !(dbEntity.getDataset() instanceof HttpDataset dbDataset)) {
            return;
        }
        Map<String, KeyVal> oldHeaders = new java.util.HashMap<>();
        if (dbDataset.getHeaderList() != null) {
            for (KeyVal oldHeader : dbDataset.getHeaderList()) {
                if (oldHeader != null && StringUtils.isNotBlank(oldHeader.getKey())) {
                    oldHeaders.put(normalizeHeaderKey(oldHeader.getKey()), oldHeader);
                }
            }
        }
        if (updateDataset.getHeaderList() == null) {
            return;
        }
        for (KeyVal updateHeader : updateDataset.getHeaderList()) {
            if (updateHeader == null
                    || !Boolean.TRUE.equals(updateHeader.getEncrypted())
                    || StringUtils.isBlank(updateHeader.getKey())
                    || (StringUtils.isNotBlank(updateHeader.getVal()) && !"******".equals(updateHeader.getVal()))) {
                continue;
            }
            KeyVal oldHeader = oldHeaders.get(normalizeHeaderKey(updateHeader.getKey()));
            if (oldHeader != null) {
                updateHeader.setVal(oldHeader.getVal());
            }
        }
    }

    private static String normalizeHeaderKey(String key) {
        return key.trim().toLowerCase(Locale.ROOT);
    }
}
