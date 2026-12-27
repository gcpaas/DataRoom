<script setup lang="ts">
import { ref } from 'vue'
import { Codemirror } from 'vue-codemirror'
import { json } from '@codemirror/lang-json'
import { eclipse } from '@uiw/codemirror-theme-eclipse'
import { Delete, Plus } from '@element-plus/icons-vue'
import DrSelectField from '../designer/components/DrSelectField.vue'
import ConfigField from './ConfigField.vue'
import EditorTitle from './EditorTitle.vue'
import { configSchema, type Config } from './definition'

const config = defineModel<Config>({ required: true })
const tab = ref('样式属性')
const types = { text: '文本', number: '数字', color: '颜色', switch: '开关', select: '下拉' }
const editing = ref<'示例数据' | '全部配置'>()
const extensions = [json(), eclipse]
const text = ref('')
const error = ref('')

type Property = Config['properties'][number]
function changeType(p: Property) {
  p.value = p.type === 'number' ? 0 : p.type === 'switch' ? false : ''
  delete p.options
  delete p.unit
  delete p.pairColor
  if (p.type === 'select') p.options = [{ label: '', value: '' }]
}
function changeOptionValue(p: Property, index: number, value: string) {
  const option = p.options?.[index]
  if (!option) return
  if (p.value === option.value) p.value = value
  option.value = value
}
function removeOption(p: Property, index: number) {
  const removed = p.options?.splice(index, 1)[0]
  if (removed?.value === p.value) p.value = p.options?.[0]?.value ?? ''
}
function editJson(mode: '示例数据' | '全部配置') {
  editing.value = mode
  error.value = ''
  text.value = JSON.stringify(mode === '示例数据' ? config.value.mock : config.value, null, 2)
}
function apply() {
  try {
    const data = JSON.parse(text.value)
    if (editing.value === '示例数据') config.value.mock = configSchema.shape.mock.parse(data)
    else config.value = configSchema.parse(data)
    editing.value = undefined
  } catch (e) {
    error.value = String(e).slice(0, 500)
  }
}
</script>

<template>
  <section class="settings">
    <div class="toolbar">
      <EditorTitle>配置</EditorTitle>
      <div class="toolbar-actions">
        <el-button class="config-panel-text" link type="primary" @click="editJson('全部配置')">配置 JSON</el-button>
        <el-segmented v-model="tab" :options="['样式属性', '数据集', '交互事件']">
          <template #default="{ item }"
            ><span class="tab-label">{{ item }}</span></template
          >
        </el-segmented>
      </div>
    </div>
    <div :key="tab" class="scroll">
      <template v-if="tab === '样式属性'">
        <div v-for="(p, index) in config.properties" :key="index" class="entry">
          <div class="fields">
            <ConfigField label="面板分组" hint="同名的属性会归入画布样式面板中的同一个折叠分组。">
              <el-input v-model="p.group" placeholder="如：柱形" aria-label="面板分组" />
            </ConfigField>
            <ConfigField label="显示名称" hint="画布使用者在样式面板中看到的属性名称。">
              <el-input v-model="p.label" placeholder="如：柱子颜色" aria-label="显示名称" />
            </ConfigField>
            <ConfigField label="属性标识" :hint="`源码通过 options.${p.key || 'color'} 读取。标识须唯一，改名后需同步修改源码。`">
              <el-input v-model="p.key" placeholder="如：color" aria-label="属性标识"><template #prefix>options.</template></el-input>
            </ConfigField>
            <ConfigField label="控件类型" hint="决定样式面板使用的输入控件。切换类型会重置默认值和该类型的附加设置。">
              <DrSelectField v-model="p.type" font-only aria-label="控件类型" @change="changeType(p)">
                <el-option v-for="(name, type) in types" :key="type" :label="name" :value="type" />
              </DrSelectField>
            </ConfigField>
            <ConfigField label="默认值" hint="预览和新插入的组件使用这个值。画布中已单独设置的值优先。">
              <el-input-number
                v-if="p.type === 'number'"
                class="dr-config-panel__control"
                aria-label="默认值"
                :model-value="Number(p.value)"
                :controls="false"
                @update:model-value="p.value = $event ?? 0"
              />
              <el-switch v-else-if="p.type === 'switch'" v-model="p.value" aria-label="默认值" />
              <el-color-picker v-else-if="p.type === 'color'" aria-label="默认值" :model-value="String(p.value)" show-alpha @update:model-value="p.value = $event ?? ''" />
              <DrSelectField v-else-if="p.type === 'select'" v-model="p.value" font-only aria-label="默认值" placeholder="默认选项">
                <el-option v-for="(opt, i) in p.options" :key="i" :label="opt.label" :value="opt.value" :disabled="!opt.label.trim() || !opt.value.trim()" />
              </DrSelectField>
              <el-input v-else aria-label="默认值" :model-value="String(p.value)" @update:model-value="p.value = $event" />
            </ConfigField>
            <ConfigField v-if="p.type === 'select'" class="select-options" label="下拉选项" hint="名称显示在下拉框中，值传给组件源码。选项值不能重复，修改名称不会影响已保存的值。">
              <div v-for="(opt, i) in p.options" :key="i" class="option-row">
                <el-input v-model="opt.label" placeholder="如：实线" :aria-label="`选项 ${i + 1} 名称`"><template #prefix>名称</template></el-input>
                <el-input :model-value="opt.value" placeholder="如：solid" :aria-label="`选项 ${i + 1} 值`" @update:model-value="changeOptionValue(p, i, $event)">
                  <template #prefix>值</template>
                </el-input>
                <el-button link :icon="Delete" :aria-label="`删除选项 ${i + 1}`" title="删除选项" @click="removeOption(p, i)" />
              </div>
              <el-button class="config-panel-text" link type="primary" :icon="Plus" @click="p.options?.push({ label: '', value: '' })">添加选项</el-button>
            </ConfigField>
            <template v-if="p.type === 'number'">
              <ConfigField label="显示单位" hint="仅作为数字输入框的后缀，源码收到的仍是数字，不包含单位。">
                <el-input v-model="p.unit" placeholder="如：px（可选）" aria-label="显示单位" />
              </ConfigField>
              <ConfigField label="配对颜色" hint="选中同组的颜色属性后，画布样式面板会将它与数字控件并排显示。源码仍分别读取两个属性。">
                <DrSelectField v-model="p.pairColor" font-only clearable :value-on-clear="undefined" aria-label="配对颜色" placeholder="不配对">
                  <el-option v-for="c in config.properties.filter((c) => c.group === p.group && c.type === 'color' && c.key)" :key="c.key" :value="c.key" :label="c.label" />
                </DrSelectField>
              </ConfigField>
            </template>
          </div>
          <el-button class="remove" link :icon="Delete" aria-label="删除属性" title="删除属性" @click="config.properties.splice(index, 1)" />
        </div>
        <el-button class="config-panel-text" :icon="Plus" @click="config.properties.push({ group: '基础样式', key: '', label: '', type: 'text', value: '' })">添加属性</el-button>
      </template>
      <template v-else-if="tab === '数据集'">
        <div v-for="(field, index) in config.fields" :key="index" class="entry">
          <div class="fields">
            <ConfigField label="字段标识" :hint="`映射后可通过 rows[0].${field.name || 'amount'} 读取首行数据。示例数据也使用这个键。`">
              <el-input v-model="field.name" placeholder="如：amount" aria-label="字段标识"><template #prefix>row.</template></el-input>
            </ConfigField>
            <ConfigField label="显示名称" hint="使用者在画布中绑定数据集时看到的字段名称，不是数据源的列名。">
              <el-input v-model="field.desc" placeholder="如：销售额" aria-label="显示名称" />
            </ConfigField>
            <ConfigField label="绑定规则" hint="必填表示需要绑定数据列。多选允许绑定多列，源码按绑定顺序收到数组，否则收到单个值。">
              <div class="rules">
                <el-checkbox v-model="field.required" class="config-panel-text">必填</el-checkbox>
                <el-checkbox v-model="field.multiple" class="config-panel-text">多选</el-checkbox>
              </div>
            </ConfigField>
          </div>
          <el-button class="remove" link :icon="Delete" aria-label="删除字段" title="删除字段" @click="config.fields.splice(index, 1)" />
        </div>
        <el-button class="config-panel-text" :icon="Plus" @click="config.fields.push({ name: '', desc: '', required: true, multiple: false })">添加字段</el-button>
        <el-button class="config-panel-text" @click="editJson('示例数据')">示例数据（{{ config.mock.length }} 行）</el-button>
      </template>
      <template v-else>
        <div v-for="(event, index) in config.events" :key="index" class="event">
          <div class="entry">
            <div class="fields">
              <ConfigField label="事件名称" hint="使用者在画布交互面板中选择的事件名称。">
                <el-input v-model="event.name" placeholder="如：单击" aria-label="事件名称" />
              </ConfigField>
              <ConfigField label="事件标识" :hint="`与源码中触发事件的第二个参数一致：emit('behavior', '${event.method || 'click'}', payload)`">
                <el-input v-model="event.method" placeholder="如：click" aria-label="事件标识" />
              </ConfigField>
              <ConfigField label="事件描述" hint="说明何时触发事件，以及向交互动作传递什么数据。">
                <el-input v-model="event.desc" placeholder="如：单击柱子时返回该行数据" aria-label="事件描述" />
              </ConfigField>
            </div>
            <el-button class="remove" link :icon="Delete" aria-label="删除事件" title="删除事件" @click="config.events.splice(index, 1)" />
          </div>
          <div v-for="(param, i) in event.paramsList" :key="i" class="entry">
            <div class="fields">
              <ConfigField label="参数标识" :hint="`对应事件传出对象中的键，例如 payload.${param.name || 'amount'}。`">
                <el-input v-model="param.name" placeholder="如：amount" aria-label="参数标识" />
              </ConfigField>
              <ConfigField label="参数名称" hint="交互配置中展示的参数名称，用来说明传出值的含义。">
                <el-input v-model="param.desc" placeholder="如：销售额" aria-label="参数名称" />
              </ConfigField>
              <ConfigField label="参数类型" hint="与源码中实际传出的值类型保持一致。这里仅声明类型，不转换数据。">
                <DrSelectField v-model="param.type" font-only aria-label="参数类型"
                  ><el-option v-for="t in ['string', 'number', 'boolean', 'object', 'array']" :key="t" :value="t"
                /></DrSelectField>
              </ConfigField>
            </div>
            <el-button class="remove" link :icon="Delete" aria-label="删除参数" title="删除参数" @click="event.paramsList.splice(i, 1)" />
          </div>
          <el-button class="config-panel-text" link type="primary" :icon="Plus" @click="event.paramsList.push({ name: '', desc: '', type: 'string' })">添加参数</el-button>
        </div>
        <el-button class="config-panel-text" :icon="Plus" @click="config.events.push({ name: '', method: '', desc: '', paramsList: [] })">添加事件</el-button>
      </template>
    </div>
    <el-dialog v-if="editing" :model-value="true" :title="editing" width="60%" :close-on-click-modal="false" @close="editing = undefined">
      <Codemirror v-model="text" :extensions="extensions" :style="{ height: '52vh' }" />
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <template #footer><el-button @click="editing = undefined">取消</el-button><el-button type="primary" @click="apply">应用</el-button></template>
    </el-dialog>
  </section>
</template>

<style scoped>
.settings {
  min-height: 0;
  display: flex;
  flex-direction: column;
}
.toolbar,
.toolbar-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.toolbar {
  padding: 10px 16px;
  border-block: 1px solid var(--el-border-color-light);
}
.toolbar-actions {
  margin-inline-start: auto;
  justify-content: flex-end;
}
.tab-label {
  font-size: var(--el-font-size-extra-small);
}
.scroll {
  container-type: inline-size;
  overflow: auto;
  padding: 12px 16px 16px;
}
.scroll > .entry,
.event {
  padding-bottom: 12px;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--el-border-color-lighter);
}
.entry {
  --caption-space: 22px;
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  /* 标签、首行控件、换行后的其余字段。 */
  grid-template-rows: var(--caption-space) var(--el-component-size) auto;
  align-items: start;
  column-gap: 10px;
}
.remove {
  grid-area: 2 / 2;
  align-self: center;
}
.fields {
  --el-font-size-base: var(--el-font-size-extra-small);
  grid-area: 1 / 1 / -1 / 2;
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px 12px;
}
.event .entry {
  margin-bottom: 10px;
}
.select-options {
  grid-column: 1 / -1;
}
.option-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr)) auto;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
.rules {
  display: flex;
  flex-wrap: wrap;
}
@container (max-width: 500px) {
  .fields {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@container (max-width: 350px) {
  .fields {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
