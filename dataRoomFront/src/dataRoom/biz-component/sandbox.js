// 通过 ?raw 作为独立文档加载。宿主仅传入本实例的渲染数据，不暴露请求客户端或凭证。
window.addEventListener(
  'message',
  async (event) => {
    if (event.source !== parent || !event.ports[0]) return
    const port = event.ports[0]
    const { script, render, css, scope, libraries, capture, state } = event.data
    const fail = (error) => port.postMessage({ type: 'error', message: String(error?.message || error) })
    window.addEventListener('error', (e) => fail(e.message))
    window.addEventListener('unhandledrejection', (e) => fail(e.reason))
    const moduleUrl = (code) => URL.createObjectURL(new Blob([code], { type: 'text/javascript' }))
    try {
      const imports = Object.fromEntries(Object.entries(libraries).map(([name, code]) => [name, moduleUrl(code)]))
      const map = document.createElement('script')
      map.type = 'importmap'
      map.textContent = JSON.stringify({ imports })
      document.head.append(map)
      const style = document.createElement('style')
      style.textContent = css
      document.head.append(style)
      const { createApp, h, shallowReactive, nextTick } = await import('vue')
      const component = (await import(moduleUrl(script))).default
      component.render = (await import(moduleUrl(render))).render
      if (scope) component.__scopeId = scope
      const props = shallowReactive(state)
      const onBehavior = (method, data) => port.postMessage({ type: 'behavior', method, data: JSON.parse(JSON.stringify(data ?? {})) })
      const app = createApp({ render: () => h(component, { ...props, onBehavior }) })
      let failed = false
      app.config.errorHandler = (error) => {
        failed = true
        fail(error)
      }
      app.mount('#root')
      window.addEventListener('pagehide', () => app.unmount(), { once: true })
      port.onmessage = async ({ data }) => {
        if (data.type === 'state') Object.assign(props, data.state)
        if (data.type === 'capture' && capture) {
          try {
            if (!window.htmlToImage) await import(moduleUrl(capture))
            const blob = await window.htmlToImage.toBlob(document.querySelector('#root'), { pixelRatio: 1 })
            port.postMessage({ type: 'cover', blob })
          } catch (error) {
            fail(error)
          }
        }
      }
      await nextTick()
      if (!failed) port.postMessage({ type: 'ready' })
    } catch (error) {
      fail(error)
    }
  },
  { once: true },
)
