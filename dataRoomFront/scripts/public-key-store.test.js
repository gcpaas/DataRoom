import assert from 'node:assert/strict'
import { test } from 'node:test'
import { createPinia } from 'pinia'
import { createServer } from 'vite'

test('public key is lazy, retryable, and shared only within the same Pinia instance', async () => {
  const server = await createServer({
    configFile: false,
    server: { middlewareMode: true, hmr: false, watch: null, ws: false },
  })
  try {
    const { usePublicKeyStore } = await server.ssrLoadModule('/src/dataRoom/stores/publicKey.ts')
    const { default: api } = await server.ssrLoadModule('/src/dataRoom/utils/request.ts')
    let calls = 0
    let resolveRequest
    api.get = (path) => {
      assert.equal(path, '/dataRoom/sys/publicKey')
      calls++
      return new Promise(resolve => { resolveRequest = resolve })
    }
    const store = usePublicKeyStore(createPinia())
    assert.equal(calls, 0)
    const empty = store.getPublicKey()
    resolveRequest(' ')
    await assert.rejects(empty)
    const first = store.getPublicKey(), concurrent = store.getPublicKey()
    assert.equal(calls, 2)
    resolveRequest('test-key')
    assert.deepEqual(await Promise.all([first, concurrent]), ['test-key', 'test-key'])
    assert.equal(await store.getPublicKey(), 'test-key')
    assert.equal(calls, 2)
    const fresh = usePublicKeyStore(createPinia())
    api.get = () => Promise.reject(new Error('network'))
    await assert.rejects(fresh.getPublicKey(), /network/)
    api.get = async () => 'new-key'
    assert.equal(await fresh.getPublicKey(), 'new-key')
  } finally {
    await server.close()
  }
})
