import { defineStore } from 'pinia'
import { ref } from 'vue'
import request from '../utils/request'

export const usePublicKeyStore = defineStore('rsaPublicKey', () => {
  const publicKey = ref('')
  let pending: Promise<string> | undefined

  function getPublicKey(): Promise<string> {
    if (publicKey.value) return Promise.resolve(publicKey.value)
    if (!pending) {
      pending = request.get<string>('/dataRoom/sys/publicKey').then((value) => {
        if (typeof value !== 'string' || !value.trim()) throw new Error('未获取到 RSA 公钥，请重试')
        publicKey.value = value.trim()
        return publicKey.value
      }).finally(() => { pending = undefined })
    }
    return pending
  }

  return { publicKey, getPublicKey }
})
