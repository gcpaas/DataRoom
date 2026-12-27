<!-- 控制面板 -->
<script setup lang="ts">
import { computed, ref, watch, defineAsyncComponent, inject } from 'vue'
import { Delete, Setting } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { Codemirror } from 'vue-codemirror'
import { json } from '@codemirror/lang-json'
import { javascript } from '@codemirror/lang-javascript'
import beautify from 'js-beautify'
import { eclipse } from '@uiw/codemirror-theme-eclipse'
import { EditorState } from '@codemirror/state'
import { EditorView } from '@codemirror/view'
import { getComponentBehaviors, getComponentDatasetFields, getComponentMockDataset, isCustomBehaviorsComponent } from '@/dataRoom/components/AutoInstall.ts'
import type { DatasetEntity, DatasetInputParam, DatasetOutputParam } from '@/dataRoom/dataset/api'
import { datasetApi } from '@/dataRoom/dataset/api'
import { DrConst } from '@/dataRoom/constants/DrConst.ts'
import type { CanvasInst } from '@/dataRoom/designer/types/CanvasInst.ts'
import {
  captureChartLayoutState,
  type ChartLayoutState,
} from '@/dataRoom/designer/utils/editor-history.ts'
import type { ChartConfig } from '@/dataRoom/components/type/ChartConfig.ts'
import type { ChartDatasetField } from '@/dataRoom/components/type/ChartDatasetField.ts'
import type { ChartMockDataset } from '@/dataRoom/components/type/ChartMockDataset.ts'
import type { Behavior } from '@/dataRoom/components/type/Behavior.ts'
import type { GlobalVariable } from '@/dataRoom/designer/types/GlobalVariable.ts'
import type { ChartAction } from '@/dataRoom/components/type/ChartAction.ts'
import DrNumberField from './DrNumberField.vue'
import DrInputField from './DrInputField.vue'
import DrSelectField from './DrSelectField.vue'
import ConfigCollapse, { type ConfigCollapseName } from './ConfigCollapse.vue'
import ConfigCollapseItem from './ConfigCollapseItem.vue'
import { useDefinition } from '@/dataRoom/biz-component/useDefinition'

const canvasInst = inject(DrConst.CANVAS_INST) as CanvasInst
/**
 * 懒加载数据集管理页面
 */
const DatasetManage = defineAsyncComponent(() => import('@/dataRoom/dataset/index.vue'))
/**
 * 懒加载交互配置对话框
 */
const BehaviorConfigDialog = defineAsyncComponent(() => import('./BehaviorConfigDialog.vue'))

const { chart, globalVariableList = [] } = defineProps<{
  chart: ChartConfig<unknown>
  globalVariableList?: GlobalVariable[]
}>()

// 默认激活样式tab
const activeTab = ref('style')
// 数据面板默认展开全部分组，允许独立折叠
const activeDataCollapse = ref<ConfigCollapseName | ConfigCollapseName[]>(['dataset', 'fields', 'params', 'script'])
const chartConfig = computed(() => chart)
const { definition: bizDefinition } = useDefinition(() => chart)

/**
 * 位置/尺寸输入框开始编辑时捕获布局快照，提交时对比快照记录历史
 */
let layoutSnapshot: ChartLayoutState | null = null
const onLayoutEditStart = () => {
  layoutSnapshot = captureChartLayoutState(chartConfig.value)
}
const onLayoutEditCommit = () => {
  if (!layoutSnapshot) {
    return
  }
  const after = captureChartLayoutState(chartConfig.value)
  canvasInst.commitChartLayout(chartConfig.value.id, layoutSnapshot, after, '调整位置尺寸')
  layoutSnapshot = after
}

/**
 * 自定义图层值：任意整数（可为负数），z 越大越靠顶层
 */
const onLayerZChange = (value: number) => {
  canvasInst.setChartLayerZ(chartConfig.value.id, value)
}
const mockDatasetEditorExtensions = [
  json(),
  eclipse,
  EditorState.readOnly.of(true),
  EditorView.editable.of(false),
]

// 数据集选择对话框
const datasetDialogVisible = ref(false)
const selectedDataset = ref<DatasetEntity | null>(null)
const datasetName = ref('')
const datasetFields = ref<ChartDatasetField[]>([])
const mockDataset = ref<ChartMockDataset | null>(null)
const mockDatasetDialogVisible = ref(false)
const behaviors = ref<Behavior[]>([])
const behaviorConfigDialogVisible = ref(false)
const currentBehavior = ref<Behavior | null>(null)
// 自定义交互事件（组件在 install.ts 中导出 customBehaviors 标识时启用）
const customBehaviorMode = ref(false)
const newBehaviorName = ref('')
// ECharts 原生事件名约定为小写字母/数字，如 click、legendselectchanged
const CUSTOM_BEHAVIOR_NAME_PATTERN = /^[a-z][a-zA-Z0-9]*$/
const scriptDialogVisible = ref(false)
const draftScript = ref('')
const scriptEditorExtensions = [javascript(), eclipse]
// 数据集输出字段列表
const datasetOutputList = ref<DatasetOutputParam[]>([])
// 数据集输入参数列表
const datasetInputList = ref<DatasetInputParam[]>([])
// 计算属性：过滤出有效的数据集输入参数
const validDatasetInputList = computed(() => {
  if (!chartConfig.value.dataset?.params) {
    return []
  }
  return datasetInputList.value.filter((input) => {
    return chartConfig.value.dataset.params && chartConfig.value.dataset.params[input.name]
  })
})
// 表单引用
const dataFormRef = ref()
// 表单校验规则
const dataFormRules = computed(() => {
  const rules: Record<string, Array<{ required: boolean; message: string; trigger: string }>> = {}
  datasetFields.value.forEach((field) => {
    if (field.required) {
      rules[`fields.${field.name}`] = [{ required: true, message: `请选择${field.desc}`, trigger: 'change' }]
    }
  })
  return rules
})
const mockDatasetJson = computed(() => {
  if (!mockDataset.value) {
    return ''
  }
  return JSON.stringify(mockDataset.value.dataset, null, 2)
})

const mockDatasetFieldRows = computed(() => {
  if (!mockDataset.value) {
    return []
  }
  return mockDataset.value.fields.map((mockField) => {
    const fieldMeta = datasetFields.value.find((field) => field.name === mockField.name)
    return {
      desc: fieldMeta?.desc || mockField.name,
      bindName: mockField.bindName,
    }
  })
})

/**
 * 初始化组件相关数据
 * 根据组件类型获取对应的数据集字段、行为等属性
 */
const initComponentData = () => {
  const config = bizDefinition.value?.config
  datasetFields.value = config?.fields ?? getComponentDatasetFields(chart.type)
  mockDataset.value = config ? { dataset: config.mock, fields: config.fields.map(({ name }) => ({ name, bindName: name })) } : getComponentMockDataset(chart.type)
  behaviors.value = config?.events ?? getComponentBehaviors(chart.type)
  customBehaviorMode.value = isCustomBehaviorsComponent(chart.type)
  newBehaviorName.value = ''
  // 加载数据集名称
  loadDatasetName()
  // 初始化字段为数组
  initDatasetFields()
}

// 加载数据集名称、输出字段和输入参数
const loadDatasetName = async () => {
  datasetName.value = ''
  datasetOutputList.value = []
  datasetInputList.value = []
  if (chartConfig.value.dataset?.code) {
    const detail = await datasetApi.detail(chartConfig.value.dataset?.code)
    datasetName.value = detail.name
    chartConfig.value.dataset.datasetType = detail.datasetType || ''
    datasetOutputList.value = detail.outputList || []
    datasetInputList.value = detail.inputList || []
    // 初始化 params 结构
    initDatasetParams()
  }
}

// 初始化数据集参数
const initDatasetParams = () => {
  if (!chartConfig.value.dataset.params) {
    chartConfig.value.dataset.params = {}
  }
  // 为每个入参初始化配置（如果不存在）
  datasetInputList.value.forEach((input) => {
    if (!chartConfig.value.dataset.params) {
      chartConfig.value.dataset.params = {}
    }
    if (!chartConfig.value.dataset.params[input.name]) {
      chartConfig.value.dataset.params[input.name] = {
        from: 'globalVar',
        variableName: '',
        defaultValue: input.defaultVal || '',
      }
    }
  })
}

// 初始化数据集字段
const initDatasetFields = () => {
  if (!chartConfig.value.dataset.fields) {
    chartConfig.value.dataset.fields = {}
  }
  // 为每个字段初始化为数组（如果不存在或不是数组）
  datasetFields.value.forEach((field) => {
    const currentValue = chartConfig.value.dataset.fields[field.name]
    if (!currentValue) {
      // 如果字段不存在，初始化为空数组
      chartConfig.value.dataset.fields[field.name] = []
    } else if (!Array.isArray(currentValue)) {
      // 如果字段存在但不是数组，转换为数组
      chartConfig.value.dataset.fields[field.name] = currentValue ? [currentValue] : []
    }
  })
}

// 打开数据集选择对话框
const openDatasetDialog = () => {
  datasetDialogVisible.value = true
}

// 打开组件数据样例对话框
const openMockDatasetDialog = () => {
  mockDatasetDialogVisible.value = true
}

// 处理数据集选择
const handleDatasetSelect = (dataset: DatasetEntity) => {
  selectedDataset.value = dataset
}

// 取消选择
const handleCancelDataset = () => {
  datasetDialogVisible.value = false
  selectedDataset.value = null
}

// 确认选择数据集
const handleConfirmDataset = () => {
  if (selectedDataset.value) {
    console.log(selectedDataset.value)
    // 更新数据集名称到输入框
    datasetName.value = selectedDataset.value.name
    // 保存数据集编码到chartConfig
    chartConfig.value.dataset.code = selectedDataset.value.code ?? ''
    chartConfig.value.dataset.datasetType = selectedDataset.value.datasetType || ''
    // 更新输出字段列表
    datasetOutputList.value = selectedDataset.value.outputList || []
    // 更新输入参数列表
    datasetInputList.value = selectedDataset.value.inputList || []
    // 初始化参数配置
    initDatasetParams()
    // 初始化字段为数组
    initDatasetFields()
    datasetDialogVisible.value = false
    // 触发自动刷新
    triggerAutoRefresh()
  }
}

/**
 * 检查交互行为是否启用
 * @param behavior
 */
const isBehaviorEnabled = (behavior: Behavior): boolean => {
  if (!chartConfig.value.behaviors) {
    return false
  }
  const behaviorConfig = chartConfig.value.behaviors[behavior.method]
  if (!behaviorConfig) {
    return false
  }
  return !behaviorConfig.disabled
}

/**
 * 切换交互行为开关
 * @param behavior
 * @param enabled
 */
const toggleBehavior = (behavior: Behavior, enabled: string | number | boolean) => {
  const normalizedEnabled = Boolean(enabled)
  if (!chartConfig.value.behaviors) {
    chartConfig.value.behaviors = {}
  }
  const oriBehavior = chartConfig.value.behaviors[behavior.method]
  if (!oriBehavior) {
    chartConfig.value.behaviors[behavior.method] = {
      disabled: !normalizedEnabled,
      actions: [],
    }
    return
  }
  oriBehavior.disabled = !normalizedEnabled
}

/**
 * 打开交互行为配置对话框
 * @param behavior
 */
const openBehaviorConfig = (behavior: Behavior) => {
  currentBehavior.value = behavior
  behaviorConfigDialogVisible.value = true
}

/**
 * 自定义交互事件列表：事件名即 chartConfig.behaviors 的键
 */
const customBehaviorList = computed<Behavior[]>(() => {
  const behaviorsConfig = chartConfig.value.behaviors || {}
  return Object.keys(behaviorsConfig).map((eventName) => ({
    name: eventName,
    desc: '自定义 ECharts 事件，事件参数为该事件原生参数',
    method: eventName,
    paramsList: [],
  }))
})

/**
 * 添加自定义交互事件
 */
const addCustomBehavior = () => {
  const eventName = newBehaviorName.value.trim()
  if (!eventName) {
    ElMessage.warning('请输入事件名称')
    return
  }
  if (!CUSTOM_BEHAVIOR_NAME_PATTERN.test(eventName)) {
    ElMessage.warning('事件名称需以字母开头，仅包含字母和数字，如 click、legendselectchanged')
    return
  }
  if (!chartConfig.value.behaviors) {
    chartConfig.value.behaviors = {}
  }
  if (chartConfig.value.behaviors[eventName]) {
    ElMessage.warning(`事件 ${eventName} 已存在`)
    return
  }
  chartConfig.value.behaviors[eventName] = {
    disabled: false,
    actions: [],
  }
  newBehaviorName.value = ''
}

/**
 * 删除自定义交互事件
 * @param behavior
 */
const removeCustomBehavior = (behavior: Behavior) => {
  if (!chartConfig.value.behaviors) {
    return
  }
  delete chartConfig.value.behaviors[behavior.method]
}

const openScriptDialog = () => {
  draftScript.value = chartConfig.value.dataset.script ?? ''
  scriptDialogVisible.value = true
}

const formatScript = () => {
  draftScript.value = beautify.js(draftScript.value, {
    indent_size: 2,
    end_with_newline: true,
  })
}

const applyScriptDialog = () => {
  chartConfig.value.dataset.script = draftScript.value
  scriptDialogVisible.value = false
  triggerAutoRefresh()
}

/**
 * 获取数据集参数配置
 * @param paramName 参数名称
 */
const getParamConfig = (paramName: string) => {
  if (!chartConfig.value.dataset?.params) {
    return null
  }
  return chartConfig.value.dataset.params[paramName] || null
}

/**
 * 处理字段选择变化
 * 当field.multiple为false时，自动保留最新选择的项（单选效果）
 * 当field.multiple为true时，保持多选行为
 */
const handleFieldChange = (field: ChartDatasetField, newValue: string[]) => {
  if (!field.multiple && newValue.length > 1) {
    // 单选模式：只保留最新选择的项
    const arr = newValue[newValue.length - 1]!
    chartConfig.value.dataset.fields[field.name] = [arr]
  } else {
    // 多选模式：保持原样
    chartConfig.value.dataset.fields[field.name] = newValue
  }
  triggerAutoRefresh()
}

/**
 * 监听组件实例变化
 * 当chart.id改变时，说明切换了不同的组件实例，需要重新初始化
 * immediate: true 确保首次进入时也会执行
 */
watch(
  [() => chart.id, bizDefinition],
  () => {
    initComponentData()
  },
  { immediate: true },
)

/**
 * 触发组件自动刷新数据
 */
const triggerAutoRefresh = () => {
  if (!chart.id) {
    return
  }
  try {
    const autoRefreshAction: ChartAction = {
      name: 'autoRefreshData',
      type: 'refreshData',
      chartActionConfig: {
        type: 'refreshData',
        targetChartIds: [chart.id],
      },
    }
    canvasInst.triggerChartAction(
      chart.id,
      autoRefreshAction,
      {},
    )
  } catch (error) {
    console.error('触发自动刷新失败:', error)
  }
}
</script>

<template>
  <div class="dr-control-panel">
    <div class="control-tabs">
      <div class="control-tabs-header" role="tablist" aria-label="组件配置">
        <button type="button" class="control-tab" :class="{ active: activeTab === 'style' }" role="tab" :aria-selected="activeTab === 'style'" @click="activeTab = 'style'">
          样式
        </button>
        <button type="button" class="control-tab" :class="{ active: activeTab === 'data' }" role="tab" :aria-selected="activeTab === 'data'" @click="activeTab = 'data'">
          数据
        </button>
        <button
          type="button"
          class="control-tab"
          :class="{ active: activeTab === 'interaction' }"
          role="tab"
          :aria-selected="activeTab === 'interaction'"
          @click="activeTab = 'interaction'"
        >
          交互
        </button>
      </div>
      <div class="control-tabs-content">
        <section v-show="activeTab === 'style'" class="control-tab-pane" role="tabpanel">
          <div class="tab-content">
            <el-form label-width="72px" label-position="left">
              <el-form-item class="config-panel-text" label="图层名">
                <DrInputField v-model="chartConfig.title"></DrInputField>
              </el-form-item>
              <el-form-item class="config-panel-text" label="位置">
                <div class="chart-layout-fields">
                  <DrNumberField :precision="0" v-model="chartConfig.x" label="X" class="chart-layout-field" @edit-start="onLayoutEditStart" @edit-commit="onLayoutEditCommit" />
                  <DrNumberField :precision="0" v-model="chartConfig.y" label="Y" class="chart-layout-field" @edit-start="onLayoutEditStart" @edit-commit="onLayoutEditCommit" />
                </div>
              </el-form-item>
              <el-form-item class="config-panel-text" label="尺寸">
                <div class="chart-layout-fields">
                  <DrNumberField :precision="0" v-model="chartConfig.w" label="W" :min="1" class="chart-layout-field" @edit-start="onLayoutEditStart" @edit-commit="onLayoutEditCommit" />
                  <DrNumberField :precision="0" v-model="chartConfig.h" label="H" :min="1" class="chart-layout-field" @edit-start="onLayoutEditStart" @edit-commit="onLayoutEditCommit" />
                </div>
              </el-form-item>
              <el-form-item class="config-panel-text" label="层级">
                <DrNumberField :precision="0" :model-value="chartConfig.z" @update:model-value="onLayerZChange" />
              </el-form-item>
            </el-form>
            <slot></slot>
          </div>
        </section>
        <section v-show="activeTab === 'data'" class="control-tab-pane" role="tabpanel">
          <div class="tab-content">
            <ConfigCollapse v-model="activeDataCollapse" :accordion="false" class="dr-collapse">
              <!-- 数据集选择 -->
              <ConfigCollapseItem name="dataset" title="数据集选择">
                <el-form ref="dataFormRef" :model="chartConfig.dataset" :rules="dataFormRules">
                  <el-form-item>
                    <DrInputField v-model="datasetName" aria-label="数据集" placeholder="请选择数据集" readonly @click="openDatasetDialog" class="dataset-picker-input">
                      <template #suffix>
                        <el-button size="small" text @click.stop="openMockDatasetDialog">数据样例</el-button>
                      </template>
                    </DrInputField>
                  </el-form-item>
                </el-form>
              </ConfigCollapseItem>

              <!-- 字段绑定 -->
              <ConfigCollapseItem name="fields" title="组件字段绑定">
                <el-form ref="dataFormRef" class="fields-binding-form" :model="chartConfig.dataset" :rules="dataFormRules" label-position="top">
                  <el-form-item class="config-panel-text" v-for="field in datasetFields" :key="field.name" :label="field.desc" :prop="'fields.' + field.name" :required="field.required">
                    <DrSelectField
                      :model-value="chartConfig.dataset.fields[field.name]"
                      @update:model-value="(val: string[]) => handleFieldChange(field, val)"
                      :placeholder="`请选择${field.desc}`"
                      multiple
                      :multiple-limit="field.multiple ? 10 : 0"
                      filterable
                      allow-create
                      default-first-option
                      clearable
                      class="field-full"
                    >
                      <el-option v-for="output in datasetOutputList" :key="output.name" :label="output.name" :value="output.name">
                        <div class="custom-option">
                          <span class="option-name">{{ output.name }}</span>
                          <span class="option-desc">{{ output.desc }}</span>
                        </div>
                      </el-option>
                    </DrSelectField>
                  </el-form-item>
                </el-form>
              </ConfigCollapseItem>

              <!-- 数据集参数绑定 -->
              <ConfigCollapseItem name="params" title="数据集参数绑定" v-if="validDatasetInputList.length > 0">
                <el-form :model="chartConfig.dataset" label-width="72px" label-position="left">
                  <template v-for="inputParam in validDatasetInputList" :key="inputParam.name">
                    <div class="param-item">
                      <div class="param-header">
                        <span class="param-name">{{ inputParam.name }}</span>
                        <span class="param-desc" v-if="inputParam.desc">（{{ inputParam.desc }}）</span>
                      </div>

                      <el-form-item class="config-panel-text" label="参数来源" v-if="getParamConfig(inputParam.name)">
                        <DrSelectField v-model="getParamConfig(inputParam.name)!.from" placeholder="请选择参数来源" class="field-full" @change="triggerAutoRefresh">
                          <el-option label="全局变量" value="globalVar"></el-option>
                        </DrSelectField>
                      </el-form-item>

                      <el-form-item class="config-panel-text" label="变量名称" v-if="getParamConfig(inputParam.name)">
                        <DrSelectField
                          v-if="getParamConfig(inputParam.name)!.from === 'globalVar'"
                          v-model="getParamConfig(inputParam.name)!.variableName"
                          placeholder="请选择全局变量"
                          filterable
                          clearable
                          class="field-full"
                          @change="triggerAutoRefresh"
                        >
                          <el-option v-for="gVar in globalVariableList" :key="gVar.id" :label="gVar.name" :value="gVar.name">
                            <div class="custom-option">
                              <span class="option-name">{{ gVar.name }}</span>
                              <span class="option-desc">{{ gVar.remark }}</span>
                            </div>
                          </el-option>
                        </DrSelectField>
                        <DrInputField
                          v-else
                          v-model="getParamConfig(inputParam.name)!.variableName"
                          placeholder="请输入变量名称"
                          class="field-full"
                          @change="triggerAutoRefresh"
                        ></DrInputField>
                      </el-form-item>

                      <el-form-item class="config-panel-text" label="默认值" v-if="getParamConfig(inputParam.name)">
                        <DrInputField v-model="getParamConfig(inputParam.name)!.defaultValue" placeholder="请输入默认值" class="field-full" @change="triggerAutoRefresh"></DrInputField>
                      </el-form-item>
                    </div>
                  </template>
                </el-form>
              </ConfigCollapseItem>

              <!-- 数据处理 -->
              <ConfigCollapseItem name="script" title="数据处理">
                <el-form label-width="72px" label-position="left">
                  <el-form-item class="config-panel-text" label="JS脚本">
                    <el-button size="small" plain @click="openScriptDialog">编辑</el-button>
                  </el-form-item>
                </el-form>
              </ConfigCollapseItem>
            </ConfigCollapse>
          </div>
        </section>
        <section v-show="activeTab === 'interaction'" class="control-tab-pane" role="tabpanel">
          <div class="tab-content">
            <template v-if="customBehaviorMode">
              <div class="behavior-add">
                <DrInputField
                  v-model="newBehaviorName"
                  placeholder="请输入 ECharts 事件名，如 click"
                  clearable
                  @keyup.enter="addCustomBehavior"
                />
                <el-button class="config-panel-text" type="primary" @click="addCustomBehavior">添加事件</el-button>
              </div>
              <div class="behavior-list" v-if="customBehaviorList.length > 0">
                <div class="behavior-item" v-for="behavior in customBehaviorList" :key="behavior.name">
                  <div class="behavior-info">
                    <div class="behavior-name">{{ behavior.name }}</div>
                    <div class="behavior-desc">{{ behavior.desc }}</div>
                  </div>
                  <div class="behavior-controls">
                    <el-switch :model-value="isBehaviorEnabled(behavior)" @change="(val: string | number | boolean) => toggleBehavior(behavior, val)" />
                    <el-icon class="setting-icon" @click="openBehaviorConfig(behavior)">
                      <Setting />
                    </el-icon>
                    <el-icon class="delete-icon" @click="removeCustomBehavior(behavior)">
                      <Delete />
                    </el-icon>
                  </div>
                </div>
              </div>
              <el-empty class="config-panel-text" v-else description="暂无自定义事件，添加后事件名将作为 ECharts 原生事件监听" :image-size="80" />
            </template>
            <div class="behavior-list" v-else>
              <div class="behavior-item" v-for="behavior in behaviors" :key="behavior.name">
                <div class="behavior-info">
                  <div class="behavior-name">{{ behavior.name }}</div>
                  <div class="behavior-desc">{{ behavior.desc }}</div>
                </div>
                <div class="behavior-controls">
                  <el-switch :model-value="isBehaviorEnabled(behavior)" @change="(val: string | number | boolean) => toggleBehavior(behavior, val)" />
                  <el-icon class="setting-icon" @click="openBehaviorConfig(behavior)">
                    <Setting />
                  </el-icon>
                </div>
              </div>
            </div>
          </div>
        </section>
      </div>
    </div>

    <!-- 数据集选择对话框 -->
    <el-dialog v-model="datasetDialogVisible" title="选择数据集" width="80%" :close-on-click-modal="false" destroy-on-close>
      <div class="dataset-dialog-wrapper">
        <DatasetManage :selectable="true" @update:selectedDataset="handleDatasetSelect" />
      </div>
      <template #footer>
        <el-button @click="handleCancelDataset">取消</el-button>
        <el-button type="primary" @click="handleConfirmDataset">确定</el-button>
      </template>
    </el-dialog>

    <!-- 组件数据样例对话框 -->
    <el-dialog v-model="mockDatasetDialogVisible" title="数据样例" width="720px" :close-on-click-modal="false">
      <template v-if="mockDataset">
        <div class="mock-dataset-dialog">
          <div class="mock-dataset-json">
            <Codemirror
              :model-value="mockDatasetJson"
              :extensions="mockDatasetEditorExtensions"
            />
          </div>
          <el-table class="mock-dataset-table" :data="mockDatasetFieldRows" border>
            <el-table-column prop="desc" label="字段说明" min-width="220" />
            <el-table-column prop="bindName" label="样例字段" min-width="140" />
          </el-table>
        </div>
      </template>
      <el-empty v-else description="该组件暂未提供数据样例" :image-size="120" />
    </el-dialog>

    <!-- 数据处理脚本编辑对话框 -->
    <el-dialog v-model="scriptDialogVisible" title="编辑 JS脚本" width="80%" :close-on-click-modal="false" append-to-body>
      <div class="data-transform-script-dialog">
        <div class="data-transform-script-dialog__editor">
          <Codemirror
            v-model="draftScript"
            :extensions="scriptEditorExtensions"
            :indent-with-tab="true"
            :tab-size="2"
            placeholder="请输入数据处理 JS 脚本"
          />
        </div>
        <div class="data-transform-script-help">
          <div class="data-transform-script-help__title">帮助说明</div>
          <ul class="data-transform-script-help__list">
            <li>通过 <code>bep.data</code> 获取数据集返回数据</li>
            <li>通过 <code>bep.params</code> 获取本次数据集参数</li>
            <li>通过 <code>bep.globals.get(name)</code> 读取全局变量</li>
            <li>可以 <code>return</code> 新数据作为组件最终数据</li>
            <li>不 return 时使用原始 bep.data，支持原地新增字段或格式化字段值</li>
            <li>脚本异常时组件数据置空，并在控制台和页面提示错误</li>
          </ul>
        </div>
      </div>
      <template #footer>
        <el-button @click="scriptDialogVisible = false">取消</el-button>
        <el-button @click="formatScript">格式化</el-button>
        <el-button type="primary" @click="applyScriptDialog">应用</el-button>
      </template>
    </el-dialog>

    <!-- 交互配置对话框 -->
    <BehaviorConfigDialog
      v-if="behaviorConfigDialogVisible && currentBehavior"
      v-model="behaviorConfigDialogVisible"
      :behavior="currentBehavior"
      :chart="chartConfig"
      :global-variable-list="globalVariableList"
    />
  </div>
</template>

<style scoped lang="scss">
.dr-control-panel {
  box-sizing: border-box;
  width: 100%;
  min-width: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  background: var(--el-bg-color);
  border-left: 1px solid var(--el-border-color);

  .chart-layout-fields {
    display: flex;
    gap: 8px;
    width: 100%;
    min-width: 0;
  }

  .chart-layout-field {
    flex: 1;
    min-width: 0;
  }

  .control-tabs {
    display: flex;
    flex-direction: column;
    width: 100%;
    min-width: 0;
    height: 100%;
    flex: 1;
    min-height: 0;

    .control-tabs-header {
      display: flex;
      flex: 0 0 auto;
      gap: 4px;
      padding-left: 16px;
      background: var(--el-fill-color-light);
      border-bottom: 1px solid var(--el-border-color-light);
    }

    .control-tab {
      position: relative;
      min-width: 56px;
      height: 40px;
      padding: 0 12px;
      border: 0;
      background: var(--el-fill-color-light);
      color: var(--el-text-color-secondary);
      font-family: inherit;
      font-size: 12px;
      font-weight: 500;
      letter-spacing: 0;
      cursor: pointer;
      transition: color 0.2s ease;
    }

    .control-tab:hover {
      color: var(--el-text-color-regular);
    }

    .control-tab.active {
      color: var(--el-text-color-primary);
    }

    .control-tab.active::after {
      content: '';
      position: absolute;
      right: 12px;
      bottom: 0;
      left: 12px;
      height: 2px;
      background-color: var(--el-color-primary);
    }

    .control-tabs-content {
      flex: 1;
      min-height: 0;
      overflow: hidden;
    }

    .control-tab-pane {
      height: 100%;
      min-width: 0;
      overflow-x: hidden;
    }

    .tab-content {
      box-sizing: border-box;
      padding: 16px;
      height: 100%;
      min-height: 0;
      overflow-x: hidden;
      overflow-y: auto;
      background: var(--el-bg-color);

      .placeholder {
        color: var(--el-text-color-secondary);
        font-size: 12px;
        text-align: center;
        padding: 40px 0;
      }

      .fields-binding-form {
        width: 100%;
      }

      .field-full {
        width: 100%;
      }

      .dataset-picker-input {
        cursor: pointer;
      }
    }

    .dr-collapse {
      width: 100%;
    }

    .behavior-add {
      display: flex;
      align-items: center;
      gap: 8px;
      margin-bottom: 12px;
    }

    .behavior-list {
      .behavior-item {
        display: flex;
        align-items: center;
        justify-content: space-between;
        min-width: 0;
        padding: 12px;
        margin-bottom: 12px;
        background: var(--el-fill-color-blank);
        border: 1px solid var(--el-border-color);
        border-radius: 6px;

        .behavior-info {
          flex: 1;
          min-width: 0;
          margin-right: 12px;

          .behavior-name,
          .behavior-desc {
            overflow: hidden;
            text-overflow: ellipsis;
            white-space: nowrap;
          }

          .behavior-name {
            font-size: 12px;
            font-weight: 500;
            color: var(--el-text-color-primary);
            margin-bottom: 4px;
          }

          .behavior-desc {
            font-size: 12px;
            color: var(--el-text-color-secondary);
          }
        }

        .behavior-controls {
          flex: 0 0 auto;
          display: flex;
          align-items: center;
          gap: 12px;

          .setting-icon {
            color: var(--el-text-color-regular);
            cursor: pointer;

            &:hover {
              color: var(--el-color-primary);
            }
          }

          .delete-icon {
            color: var(--el-text-color-regular);
            cursor: pointer;

            &:hover {
              color: var(--el-color-danger);
            }
          }
        }
      }
    }
  }
}

// 自定义下拉选项样式
.custom-option {
  display: flex;
  justify-content: space-between;
  align-items: center;
  width: 100%;

  .option-name {
    flex: 1;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    color: var(--el-text-color-primary);
  }

  .option-desc {
    flex-shrink: 0;
    margin-left: 12px;
    color: var(--el-text-color-secondary);
    font-size: 12px;
    text-align: right;
  }
}

// 数据集选择对话框样式
.dataset-dialog-wrapper {
  height: calc(70vh - 120px);
  overflow: hidden;

  :deep(.dr-dataset) {
    height: 100%;
    overflow: hidden;
  }

  :deep(.dataset-left) {
    flex-shrink: 0;
    height: 100%;
  }

  :deep(.dataset-left .tree-content) {
    flex: 1;
    overflow: hidden;
  }

  :deep(.dataset-right) {
    flex: 1;
    min-width: 0;
    overflow: hidden;
  }
}

.mock-dataset-dialog {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.mock-dataset-json {
  max-height: 320px;
  overflow: auto;
  border: 1px solid var(--el-border-color-light);
  border-radius: 8px;
  overflow: hidden;

  :deep(.cm-editor) {
    height: 320px;
    max-width: 100%;
    font-family: 'JetBrains Mono', 'SF Mono', SFMono-Regular, ui-monospace, Menlo, monospace;
    font-size: 13px;
  }

  :deep(.cm-scroller) {
    overflow: auto;
  }
}

.data-transform-script-dialog {
  display: flex;
  flex-direction: column;
  gap: 16px;
  height: calc(80vh - 220px);
  min-height: 436px;
  overflow: hidden;
}

.data-transform-script-dialog__editor {
  flex: 1 1 auto;
  min-height: 0;
  box-sizing: border-box;
  border: 1px solid var(--el-border-color-light);
  border-radius: 8px;
  overflow: hidden;
}

.data-transform-script-dialog__editor :deep(.cm-editor) {
  height: 100%;
  font-family: 'JetBrains Mono', 'SF Mono', SFMono-Regular, ui-monospace, Menlo, monospace;
  font-size: 13px;
}

.data-transform-script-dialog__editor :deep(.cm-scroller) {
  overflow: auto;
}

.data-transform-script-help {
  flex: 0 0 220px;
  height: 220px;
  box-sizing: border-box;
  overflow-wrap: anywhere;
  padding: 12px;
  border: 1px solid var(--el-border-color-light);
  border-radius: 8px;
  background: var(--el-fill-color-extra-light);
  color: var(--el-text-color-regular);
}

.data-transform-script-help__title {
  margin-bottom: 8px;
  color: var(--el-text-color-primary);
  font-size: 14px;
  font-weight: 500;
  letter-spacing: 0;
}

.data-transform-script-help__list {
  margin: 0;
  padding-left: 18px;
  color: var(--el-text-color-regular);
  font-size: 12px;
  line-height: 1.7;
  letter-spacing: 0;
}

.mock-dataset-table {
  width: 100%;
}

// 参数项样式
.param-item {
  padding: 12px 0;
  margin-bottom: 12px;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color);
  border-radius: 6px;

  .param-header {
    margin-bottom: 12px;
    font-weight: 500;

    .param-name {
      color: var(--el-text-color-primary);
      font-size: 12px;
    }

    .param-desc {
      color: var(--el-text-color-secondary);
      font-size: 12px;
      margin-left: 4px;
    }
  }
}
</style>
