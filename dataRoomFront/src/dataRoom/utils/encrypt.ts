import JSEncrypt from 'jsencrypt'
import { usePublicKeyStore } from '../stores/publicKey'

export async function encryptByRsa(text: string): Promise<string> {
  if (!text) return ''
  const rsa = new JSEncrypt()
  rsa.setPublicKey(await usePublicKeyStore().getPublicKey())
  const ciphertext = rsa.encrypt(text)
  if (!ciphertext) throw new Error('RSA 加密失败，请检查输入或刷新后重试')
  return ciphertext
}
