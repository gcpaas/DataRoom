import { parse, compileScript, compileTemplate, compileStyle } from 'vue/compiler-sfc'

// 仅编译，不在宿主页面求值。实例在独立文档中运行，可共用固定 scope id。
export function compileComponent(source: string) {
  const filename = 'BusinessComponent.vue'
  const id = 'data-v-biz'
  const { descriptor, errors } = parse(source, { filename })
  if (errors.length) throw errors[0]
  if (!descriptor.template) throw new Error('缺少 template')
  for (const block of [descriptor.template, descriptor.script, descriptor.scriptSetup, ...descriptor.styles]) {
    if (block?.src || (block?.lang && !['js', 'css', 'html'].includes(block.lang))) throw new Error('仅支持内联 HTML、JavaScript 和 CSS')
  }
  const script = descriptor.script || descriptor.scriptSetup ? compileScript(descriptor, { id }) : null
  const scoped = descriptor.styles.some((s) => s.scoped)
  const template = compileTemplate({ filename, id, scoped, source: descriptor.template.content, transformAssetUrls: false, compilerOptions: { bindingMetadata: script?.bindings } })
  if (template.errors.length) throw template.errors[0]
  const css = descriptor.styles
    .map((style) => {
      const result = compileStyle({ filename, id, scoped: style.scoped, source: style.content })
      if (result.errors.length) throw result.errors[0]
      return result.code
    })
    .join('\n')
  return { script: script?.content ?? 'export default {}', render: template.code, css, scope: scoped ? id : undefined }
}
