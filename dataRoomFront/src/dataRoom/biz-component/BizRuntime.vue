<script setup lang="ts">
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import vue from 'vue/dist/vue.runtime.esm-browser.prod.js?raw'
import bootstrap from './sandbox.js?raw'
import { compileComponent } from './compile'
import { withDefaults as resolveOptions, type Definition, type Values } from './definition'

const props = defineProps<{ definition: Definition; values?: Values; rows?: unknown[]; editor?: boolean }>()
const emit = defineEmits<{ behavior: [method: string, data: unknown]; ready: []; error: [message: string]; cover: [blob: Blob] }>()
const frame = ref<HTMLIFrameElement>()
const error = ref('')
const documentSource = `<!doctype html><html><head>
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline' blob:; style-src 'unsafe-inline'; img-src data: blob:; base-uri 'none'; form-action 'none'">
<style>html,body,#root{width:100%;height:100%;margin:0;overflow:hidden}</style></head>
<body><div id="root"></div><script>${bootstrap}<\/script></body></html>`
let port: MessagePort | undefined
const state = computed(() => ({ options: resolveOptions(props.definition.config, props.values), rows: props.rows ?? props.definition.config.mock }))
const snapshot = () => JSON.parse(JSON.stringify(state.value))
function fail(message: string) {
  error.value = message
  emit('error', message)
}
async function start() {
  const target = frame.value?.contentWindow
  if (!target || port) return
  const channel = new MessageChannel()
  port = channel.port1
  port.onmessage = ({ data }) => {
    if (data.type === 'ready') emit('ready')
    if (data.type === 'error') fail(String(data.message).slice(0, 1500))
    if (data.type === 'cover' && data.blob instanceof Blob && data.blob.type === 'image/png') emit('cover', data.blob)
    if (data.type === 'behavior' && props.definition.config.events.some((e) => e.method === data.method)) emit('behavior', data.method, data.data)
  }
  try {
    const code = compileComponent(props.definition.source)
    const libraries: Record<string, string> = { vue }
    if (code.script.includes('echarts')) libraries.echarts = (await import('echarts/dist/echarts.esm.min.js?raw')).default
    const capture = props.editor ? (await import('html-to-image/dist/html-to-image.js?raw')).default : undefined
    if (frame.value?.contentWindow === target) target.postMessage({ ...code, state: snapshot(), libraries, capture }, '*', [channel.port2])
  } catch (e) {
    fail(String(e))
  }
}
watch(state, () => port?.postMessage({ type: 'state', state: snapshot() }), { deep: true })
onBeforeUnmount(() => port?.close())
defineExpose({ capture: () => port?.postMessage({ type: 'capture' }) })
</script>

<template>
  <div v-if="error" class="biz-error" role="alert">{{ error }}</div>
  <iframe v-else ref="frame" class="biz-runtime" title="业务组件" sandbox="allow-scripts" referrerpolicy="no-referrer" :srcdoc="documentSource" @load="start" />
</template>

<style scoped>
.biz-runtime {
  display: block;
  border: 0;
  width: 100%;
  height: 100%;
}
.biz-error {
  color: var(--el-color-danger);
  overflow: auto;
  height: 100%;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
