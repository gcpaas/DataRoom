<script setup lang="ts">
import { computed, defineAsyncComponent, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { EditPen, MoreFilled, Plus, Search, View } from '@element-plus/icons-vue'
import folder from '../page/assets/image/目录占位符.png'
import placeholder from '../page/assets/image/仪表盘占位符.png'
import { getResourceUrl } from '../utils'
import { bizApi, type BizItem } from './api'
import { configSchema, type Definition } from './definition'

const BizRuntime = defineAsyncComponent(() => import('./BizRuntime.vue'))
const { selectable = false } = defineProps<{ selectable?: boolean }>()
const emit = defineEmits<{ select: [item?: BizItem] }>()
const router = useRouter()
const route = useRoute()
const items = ref<BizItem[]>([])
const parent = ref('root')
const search = ref('')
const loading = ref(false)
const saving = ref(false)
const selected = ref<BizItem>()
const editing = ref<Partial<BizItem> & { mode: '新增' | '编辑' | '移动' }>()
const preview = ref<Definition>()
const folders = computed(() => items.value.filter((i) => i.kind === 'directory'))
const rootDirectory = { name: '全部', code: 'root' }
const path = (code: string) => {
  const parts = [rootDirectory]
  let item = folders.value.find((i) => i.code === code)
  while (item && !parts.some((p) => p.code === item?.code)) {
    parts.splice(1, 0, { name: item.name, code: item.code })
    item = folders.value.find((i) => i.code === item?.parentCode)
  }
  return parts
}
const targets = computed(() => [
  rootDirectory,
  ...folders.value
    .filter((i) => !path(i.code).some((p) => p.code === editing.value?.code))
    .map((i) => ({
      code: i.code,
      name: path(i.code)
        .map((p) => p.name)
        .join(' / '),
    })),
])
const cards = computed(() =>
  items.value.filter(
    (i) =>
      (!selectable || i.kind === 'directory' || i.publishedRevision) &&
      (search.value.trim() ? i.name.toLowerCase().includes(search.value.trim().toLowerCase()) : i.parentCode === parent.value),
  ),
)
watch([search, parent], () => {
  selected.value = undefined
  emit('select')
})
async function load() {
  loading.value = true
  try {
    items.value = await bizApi.list()
  } finally {
    loading.value = false
  }
}
onMounted(async () => {
  await load()
  const directory = route.query.directory
  if (!selectable && typeof directory === 'string' && folders.value.some((i) => i.code === directory)) parent.value = directory
})
watch(parent, (directory) => {
  if (!selectable && directory !== route.query.directory) void router.replace({ query: directory === 'root' ? {} : { directory } })
})
async function showPreview(item: BizItem) {
  if (!item.publishedRevision) {
    ElMessage.warning('该组件尚未发布，请先在设计器中发布后再访问。')
    return
  }
  const { source, config } = await bizApi.runtime(item.code, '')
  preview.value = { source, config: configSchema.parse(config) }
}
function openDirectory(code: string) {
  search.value = ''
  parent.value = code
}
function open(item: BizItem) {
  if (item.kind === 'directory') {
    openDirectory(item.code)
  } else if (selectable) {
    selected.value = item
    emit('select', item)
  } else {
    const { href } = router.resolve({ name: 'bizComponentDesigner', params: { code: item.code } })
    window.open(href, '_blank', 'noopener')
  }
}
async function save() {
  const item = editing.value
  if (!item?.name?.trim() || saving.value) return
  saving.value = true
  try {
    const code = await bizApi.save(item)
    editing.value = undefined
    if (!item.code && item.kind === 'component') await router.push({ name: 'bizComponentDesigner', params: { code } })
    else await load()
  } finally {
    saving.value = false
  }
}
async function command(action: string, item: BizItem) {
  if (action === 'design') return open(item)
  if (action === 'preview') return showPreview(item)
  if (action === 'edit' || action === 'move') {
    editing.value = { ...item, mode: action === 'edit' ? '编辑' : '移动' }
    return
  }
  if (action === 'copy') {
    const original = await bizApi.detail(item.code)
    await bizApi.save({ ...item, code: undefined, name: `${item.name.slice(0, 96)} 副本` }, original.draft)
  } else if (action === 'delete') {
    if (!(await ElMessageBox.confirm(`确定删除“${item.name}”？`, '删除确认', { type: 'warning' }).catch(() => false))) return
    await bizApi.remove(item.code)
  }
  await load()
}
</script>

<template>
  <section v-loading="loading" class="biz-catalog" :class="{ picker: selectable }">
    <header>
      <div class="search"><el-input v-model="search" clearable :prefix-icon="Search" placeholder="搜索全部业务组件和目录" /></div>
      <el-button v-if="!selectable" type="primary" :icon="Plus" @click="editing = { mode: '新增', name: '', kind: 'component', parentCode: parent }">新增</el-button>
      <div class="breadcrumb-box">
        <el-breadcrumb separator="/">
          <el-breadcrumb-item v-for="part in path(parent)" :key="part.code">
            <el-link :underline="false" @click="openDirectory(part.code)">{{ part.name }}</el-link>
          </el-breadcrumb-item>
        </el-breadcrumb>
      </div>
    </header>
    <div class="cards">
      <article v-for="item in cards" :key="item.code" :class="{ selected: selected?.code === item.code }">
        <div class="card-thumbnail">
          <button class="cover" :aria-label="item.name" @click="open(item)">
            <img :src="item.kind === 'directory' ? folder : getResourceUrl(item.thumbnail) || placeholder" alt="" loading="lazy" />
          </button>
          <div v-if="!selectable && item.kind === 'component'" class="card-hover-overlay">
            <div class="card-hover-actions">
              <el-button :icon="EditPen" @click="open(item)">设计</el-button>
              <el-button :icon="View" @click="showPreview(item)">访问</el-button>
            </div>
          </div>
        </div>
        <footer>
          <span class="type-label">{{ item.kind === 'directory' ? '目录' : '组件' }}</span>
          <span class="name" :title="item.name" @click="open(item)">{{ item.name }}</span>
          <el-tag v-if="item.kind === 'component' && !selectable" size="small" :type="item.publishedRevision ? 'success' : 'info'">{{
            item.publishedRevision ? '已发布' : '草稿'
          }}</el-tag>
          <el-button v-if="selectable && item.publishedRevision" link @click="showPreview(item)">访问</el-button>
          <el-dropdown v-if="!selectable" trigger="click" @command="(action: string) => command(action, item)">
            <el-button link :icon="MoreFilled" aria-label="更多操作" />
            <template #dropdown
              ><el-dropdown-menu>
                <el-dropdown-item command="edit">编辑</el-dropdown-item>
                <el-dropdown-item v-if="item.kind === 'component'" command="design">设计</el-dropdown-item>
                <el-dropdown-item v-if="item.kind === 'component'" command="preview">访问</el-dropdown-item>
                <el-dropdown-item command="move">移动</el-dropdown-item>
                <el-dropdown-item v-if="item.kind === 'component'" command="copy">复制</el-dropdown-item>
                <el-dropdown-item command="delete" divided>删除</el-dropdown-item>
              </el-dropdown-menu></template
            >
          </el-dropdown>
        </footer>
      </article>
    </div>
    <el-empty v-if="!loading && !cards.length" :description="selectable ? '暂无已发布组件' : '暂无业务组件'" />
    <el-dialog v-if="editing" :model-value="true" :title="editing.mode" width="440px" append-to-body @close="editing = undefined">
      <el-form label-width="72px" label-position="left" @submit.prevent="save">
        <el-form-item v-if="editing.mode === '新增'" label="类型"
          ><el-radio-group v-model="editing.kind"
            ><el-radio-button value="component">组件</el-radio-button><el-radio-button value="directory">目录</el-radio-button></el-radio-group
          ></el-form-item
        >
        <el-form-item v-if="editing.mode !== '移动'" label="名称" required><el-input v-model="editing.name" maxlength="100" autofocus /></el-form-item>
        <el-form-item v-if="editing.mode !== '编辑'" label="所属目录"
          ><el-select v-model="editing.parentCode" filterable><el-option v-for="i in targets" :key="i.code" :label="i.name" :value="i.code" /></el-select
        ></el-form-item>
      </el-form>
      <template #footer
        ><el-button @click="editing = undefined">取消</el-button
        ><el-button type="primary" :disabled="!editing.name?.trim()" :loading="saving" @click="save">确定</el-button></template
      >
    </el-dialog>
    <el-dialog v-if="preview" :model-value="true" title="组件预览" append-to-body @close="preview = undefined">
      <div class="preview"><BizRuntime :definition="preview" /></div>
    </el-dialog>
  </section>
</template>

<style scoped>
.biz-catalog {
  height: 100%;
  box-sizing: border-box;
  padding: 20px;
  background: var(--el-bg-color-page);
  overflow: auto;
}
.picker {
  height: 60vh;
  background: var(--el-fill-color-blank);
}
header,
footer {
  display: flex;
  gap: 12px;
  align-items: center;
}
header {
  flex-wrap: wrap;
  margin-bottom: 20px;
}
.search {
  width: 260px;
}
.breadcrumb-box {
  flex: 1 1 auto;
  display: flex;
  justify-content: flex-end;
  align-items: center;
  overflow-wrap: anywhere;
}
.cards {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(min(260px, 100%), 1fr));
  gap: 18px;
}
article {
  overflow: hidden;
  border: 1px solid var(--el-border-color-light);
  border-radius: 8px;
  background: var(--el-bg-color);
}
article:hover,
.selected {
  border-color: var(--el-color-primary);
}
.selected {
  background: var(--el-color-primary-light-9);
}
.card-thumbnail {
  position: relative;
}
.card-hover-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  opacity: 0;
  pointer-events: none;
  transition: opacity 0.2s ease;
}
.card-hover-overlay::before {
  content: '';
  position: absolute;
  inset: 0;
  background: var(--el-color-primary-light-9);
  opacity: 0.86;
}
.card-hover-actions {
  position: relative;
  display: flex;
  align-items: center;
  gap: 12px;
}
article:hover .card-hover-overlay,
.card-thumbnail:focus-within .card-hover-overlay {
  opacity: 1;
  pointer-events: auto;
}
.cover {
  display: block;
  width: 100%;
  aspect-ratio: 16/9;
  padding: 0;
  border: 0;
  cursor: pointer;
  background: var(--el-fill-color-extra-light);
}
img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
}
footer {
  padding: 12px;
}
.type-label {
  flex-shrink: 0;
  font-size: 12px;
  font-weight: 500;
  line-height: 1.33;
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
  padding: 2px 8px;
  border-radius: 9999px;
}
.name {
  flex: 1;
  white-space: nowrap;
  text-overflow: ellipsis;
  overflow: hidden;
  cursor: pointer;
  font-size: 14px;
  font-weight: 400;
  color: var(--el-text-color-primary);
}
.preview {
  height: 45vh;
}
</style>
