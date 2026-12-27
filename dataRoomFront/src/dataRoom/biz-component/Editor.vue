<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, shallowRef } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, Back, Camera, Upload, VideoPlay } from '@element-plus/icons-vue'
import { Codemirror } from 'vue-codemirror'
import { html } from '@codemirror/lang-html'
import { oneDark } from '@codemirror/theme-one-dark'
import { ResourceType } from '../constants/ResourceType'
import { resourceApi } from '../resource/api'
import { createPageThumbnailUploadFile, resolveUploadedThumbnail } from '../designer/utils/page-thumbnail-save'
import { getResourceUrl } from '../utils'
import { bizApi, type BizItem } from './api'
import { configSchema, type Definition } from './definition'
import { createTemplate, templates, type TemplateKey } from './templates'
import ConfigEditor from './ConfigEditor.vue'
import EditorTitle from './EditorTitle.vue'
import BizRuntime from './BizRuntime.vue'

defineOptions({ name: 'BizComponentEditor' })
const route = useRoute()
const router = useRouter()
function back() {
  const directory = item.value?.parentCode
  void router.push({ name: 'bizComponent', query: directory && directory !== 'root' ? { directory } : {} })
}
const extensions = [html(), oneDark]
const item = ref<BizItem>()
const draft = ref<Definition>(createTemplate('bar'))
const preview = shallowRef<Definition>()
const runtime = ref<InstanceType<typeof BizRuntime>>()
const input = ref<HTMLInputElement>()
const loading = ref(true)
const busy = ref(false)
const ready = ref(false)
const runId = ref(0)
const error = ref('')
const lastEvent = ref('')
const saved = ref('')
const signature = computed(() => JSON.stringify(draft.value))
const current = computed(() => JSON.stringify([signature.value, item.value?.thumbnail]))
const dirty = computed(() => !!item.value && current.value !== saved.value)
const tested = computed(() => ready.value && signature.value === JSON.stringify(preview.value))

function run() {
  const result = configSchema.safeParse(draft.value.config)
  ready.value = false
  lastEvent.value = ''
  if (!result.success) {
    const issue = result.error.issues[0]!
    error.value = `${issue.path.join('.')} ${issue.message}`
    preview.value = undefined
    return
  }
  error.value = ''
  draft.value.config = result.data
  preview.value = JSON.parse(signature.value)
  runId.value++
}
async function changeTemplate(key: TemplateKey) {
  if (
    !(await ElMessageBox.confirm(`使用“${templates[key]}”的源码、样式、数据集和交互配置替换当前内容？`, '切换模板', { type: 'warning', confirmButtonText: '替换' }).catch(
      () => false,
    ))
  )
    return
  draft.value = createTemplate(key)
  run()
}
function recordEvent(method: string, data: unknown) {
  lastEvent.value = `${method} · ${JSON.stringify(data).slice(0, 500)}`
}
async function save(publish: boolean) {
  if (!item.value || busy.value || (publish && !tested.value)) return
  const result = configSchema.safeParse(draft.value.config)
  if (!result.success) {
    run()
    return
  }
  if (publish && !(await ElMessageBox.confirm('发布后，引用此组件的页面下次加载时将使用新版本。', '发布业务组件', { confirmButtonText: '发布' }).catch(() => false))) return
  if (publish && !tested.value) return
  busy.value = true
  try {
    const snapshot = current.value
    await bizApi.save(item.value, { source: draft.value.source, config: result.data }, publish)
    item.value.revision++
    if (publish) item.value.publishedRevision = item.value.revision
    saved.value = snapshot
    ElMessage.success(publish ? '组件已发布' : '草稿已保存')
  } finally {
    busy.value = false
  }
}
async function upload(blob?: Blob) {
  if (input.value) input.value.value = ''
  if (!blob || busy.value || !item.value) return
  if (!['image/png', 'image/jpeg'].includes(blob.type) || blob.size > 5 * 1024 * 1024) {
    ElMessage.warning('请选择不超过 5 MB 的 PNG 或 JPEG 图片')
    return
  }
  busy.value = true
  try {
    const file = blob instanceof File ? blob : createPageThumbnailUploadFile(blob, item.value.code, Date.now())
    const form = new FormData()
    form.append('file', file, file.name)
    form.append('name', file.name.replace(/\.[^.]+$/, ''))
    form.append('resourceType', ResourceType.PAGE_COVER)
    const url = resolveUploadedThumbnail(await resourceApi.upload(form))
    if (!url) {
      ElMessage.error('未获取到封面地址')
      return
    }
    item.value.thumbnail = url
    ElMessage.success('封面已上传，保存后生效')
  } finally {
    busy.value = false
  }
}
function beforeUnload(event: BeforeUnloadEvent) {
  if (dirty.value) {
    event.preventDefault()
    event.returnValue = true
  }
}
onBeforeRouteLeave(async () => !dirty.value || !!(await ElMessageBox.confirm('离开将丢失未保存的修改。', '离开设计器', { confirmButtonText: '离开' }).catch(() => false)))
onBeforeUnmount(() => window.removeEventListener('beforeunload', beforeUnload))
onMounted(async () => {
  window.addEventListener('beforeunload', beforeUnload)
  try {
    const detail = await bizApi.detail(String(route.params.code))
    if (detail.kind !== 'component') return
    item.value = detail
    if (detail.draft) draft.value = { source: detail.draft.source, config: configSchema.parse(detail.draft.config) }
    run()
    saved.value = current.value
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <main v-loading="loading || busy" class="editor">
    <header>
      <el-button class="config-panel-text" text :icon="Back" @click="back">业务组件</el-button>
      <strong>{{ item?.name }}</strong>
      <el-tag v-if="item" size="small" type="info">{{ dirty ? '未保存' : item.publishedRevision === item.revision ? '已发布' : '草稿' }}</el-tag>
      <div class="spacer" />
      <el-button class="config-panel-text" :disabled="!item" @click="save(false)">保存草稿</el-button>
      <el-button class="config-panel-text" type="primary" :disabled="!tested" @click="save(true)">发布</el-button>
    </header>
    <div v-if="item" class="workspace">
      <section class="source">
        <div class="toolbar">
          <EditorTitle>组件源码</EditorTitle>
          <div class="spacer" />
          <el-dropdown trigger="click" @command="changeTemplate">
            <el-button class="config-panel-text"
              >切换模板<el-icon><ArrowDown /></el-icon
            ></el-button>
            <template #dropdown
              ><el-dropdown-menu>
                <el-dropdown-item v-for="(name, key) in templates" :key="key" :command="key">{{ name }}</el-dropdown-item>
              </el-dropdown-menu></template
            >
          </el-dropdown>
          <el-button class="config-panel-text" :icon="VideoPlay" type="primary" plain @click="run">运行预览</el-button>
        </div>
        <div class="code"><Codemirror v-model="draft.source" :extensions="extensions" :tab-size="2" :style="{ height: '100%' }" /></div>
      </section>
      <section class="right">
        <div class="toolbar">
          <EditorTitle>预览</EditorTitle>
          <el-tag v-if="preview && !tested" type="warning" size="small">{{ ready ? '待运行' : '未就绪' }}</el-tag>
          <div class="spacer" />
          <img v-if="item.thumbnail" :src="getResourceUrl(item.thumbnail)" alt="当前封面" />
          <input ref="input" type="file" hidden accept="image/png,image/jpeg" @change="upload(input?.files?.[0])" />
          <el-button class="config-panel-text" link :icon="Upload" @click="input?.click()">上传封面</el-button>
          <el-button class="config-panel-text" link :icon="Camera" :disabled="!tested" @click="runtime?.capture()">截取封面</el-button>
        </div>
        <div class="preview">
          <BizRuntime v-if="preview" :key="runId" ref="runtime" :definition="preview" editor @ready="ready = true" @error="ready = false" @behavior="recordEvent" @cover="upload" />
          <el-alert v-else-if="error" type="error" :title="error" :closable="false" />
        </div>
        <output v-if="lastEvent" :title="lastEvent">{{ lastEvent }}</output>
        <ConfigEditor v-model="draft.config" class="config" />
      </section>
    </div>
    <el-empty v-else-if="!loading" description="无法加载业务组件" />
  </main>
</template>

<style scoped>
.editor,
.right,
.source {
  display: flex;
  flex-direction: column;
  min-height: 0;
}
.editor {
  height: 100vh;
  overflow: auto;
  background: var(--el-bg-color);
  font-size: 14px;
  color: var(--el-text-color-primary);
}
header,
.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 16px;
  border-bottom: 1px solid var(--el-border-color-light);
}
.toolbar {
  box-sizing: border-box;
  flex: 0 0 52px;
  padding-block: 0;
  font-size: var(--el-font-size-extra-small);
}
header strong,
output {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.spacer {
  flex: 1;
}
.workspace {
  flex: 1;
  min-height: 520px;
  display: grid;
  grid-template-columns: minmax(360px, 1fr) minmax(480px, 1fr);
}
.source {
  border-right: 1px solid var(--el-border-color-light);
}
.code {
  flex: 1;
  min-height: 0;
  overflow: hidden;
}
.preview {
  flex: 4;
  min-height: 0;
  padding: 12px;
}
.config {
  flex: 5;
}
img {
  width: 48px;
  height: 28px;
  object-fit: contain;
}
output {
  padding: 6px 16px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-light);
}
@media (max-width: 860px) {
  .workspace {
    grid-template-columns: minmax(0, 1fr);
    grid-template-rows: 60vh 85vh;
  }
  header,
  .toolbar {
    flex-wrap: wrap;
    gap: 6px;
  }
  .toolbar {
    flex-basis: auto;
    min-height: 52px;
    padding-block: 8px;
  }
}
</style>
