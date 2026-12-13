package com.gccloud.gcpaas.dataroom.core.util;

import com.gccloud.gcpaas.dataroom.core.config.DataRoomConfig;
import com.gccloud.gcpaas.dataroom.core.exception.DataRoomException;
import com.gccloud.gcpaas.dataroom.core.bean.KeyVal;
import com.gccloud.gcpaas.dataroom.core.datasource.bean.BaseDataSource;
import com.gccloud.gcpaas.dataroom.core.datasource.bean.EsDatasource;
import com.gccloud.gcpaas.dataroom.core.datasource.bean.HttpDatasource;
import com.gccloud.gcpaas.dataroom.core.datasource.bean.MqttDatasource;
import com.gccloud.gcpaas.dataroom.core.datasource.bean.RelationalDatasource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * 统一处理可逆凭据加密、用户密码哈希及旧 RSA 数据兼容。
 * 新凭据写入 AES-GCM；用户密码写入 PBKDF2 单向哈希。
 */
@Service
@Slf4j
public class CryptoService {
    private static final String STORAGE_PREFIX = "v1:";
    private static final String LEGACY_ENVELOPE_PREFIX = "enc:v1:";
    private static final String PASSWORD_ALGORITHM_PREFIX = "pbkdf2-sha256$v1$";
    private static final String LEGACY_TYPED_CREDENTIAL_PREFIX = LEGACY_ENVELOPE_PREFIX + "credential:";
    private static final String LEGACY_TYPED_PASSWORD_PREFIX = LEGACY_ENVELOPE_PREFIX + "password:" + PASSWORD_ALGORITHM_PREFIX;
    private static final String LEGACY_VERSIONED_PASSWORD_PREFIX = LEGACY_ENVELOPE_PREFIX + PASSWORD_ALGORITHM_PREFIX;
    private static final int AES_KEY_BYTES = 32;
    private static final int GCM_NONCE_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;
    private static final int PBKDF2_ITERATIONS = 600_000;
    private static final int PBKDF2_SALT_BYTES = 16;
    private static final int PBKDF2_KEY_BITS = 256;

    private final DataRoomConfig config;
    private final SecureRandom secureRandom = new SecureRandom();

    public CryptoService(DataRoomConfig config) {
        this.config = config;
    }

    /** 将需在运行时恢复的凭据加密为新版本 AES-GCM 格式。 */
    public String encryptCredential(String plaintext) {
        if (plaintext == null) {
            return null;
        }
        try {
            byte[] nonce = new byte[GCM_NONCE_BYTES];
            secureRandom.nextBytes(nonce);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, encryptionKey(), new GCMParameterSpec(GCM_TAG_BITS, nonce));
            byte[] ciphertext = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));
            byte[] payload = new byte[nonce.length + ciphertext.length];
            System.arraycopy(nonce, 0, payload, 0, nonce.length);
            System.arraycopy(ciphertext, 0, payload, nonce.length, ciphertext.length);
            return STORAGE_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(payload);
        } catch (GeneralSecurityException e) {
            log.error(ExceptionUtils.getStackTrace(e));
            throw new DataRoomException("凭据加密失败", e);
        }
    }

    /**
     * 按明确格式读取凭据。新格式认证失败时直接失败；非新格式按历史 RSA 密文解密。
     */
    public String decryptCredential(String storedValue) {
        if (storedValue == null) {
            return null;
        }
        if (storedValue.startsWith(STORAGE_PREFIX)) {
            return decryptCompactAesCredential(storedValue.substring(STORAGE_PREFIX.length()));
        }
        if (storedValue.startsWith(LEGACY_ENVELOPE_PREFIX)) {
            if (storedValue.startsWith(LEGACY_VERSIONED_PASSWORD_PREFIX)
                    || storedValue.startsWith(LEGACY_TYPED_PASSWORD_PREFIX)) {
                throw new DataRoomException("存储值是密码哈希，不是可解密凭据");
            }
            String payload = storedValue.startsWith(LEGACY_TYPED_CREDENTIAL_PREFIX)
                    ? storedValue.substring(LEGACY_TYPED_CREDENTIAL_PREFIX.length())
                    : storedValue.substring(LEGACY_ENVELOPE_PREFIX.length());
            return decryptLegacyAesCredential(payload);
        }
        return decryptLegacyRsa(storedValue, true);
    }

    /** 解密前端使用当前 RSA 公钥提交的请求字段。 */
    public String decryptClientPayload(String ciphertext) {
        return decryptLegacyRsa(ciphertext, false);
    }

    /** 将前端 RSA 加密的凭据转换为数据库使用的新 AES-GCM 格式。 */
    public String protectClientCredential(String value) {
        if (StringUtils.isBlank(value)) {
            return value;
        }
        if (value.startsWith(STORAGE_PREFIX) || value.startsWith(LEGACY_ENVELOPE_PREFIX)) {
            // 已保存的新旧 AES-GCM 凭据原样保留；同时拒绝把密码哈希误存为凭据。
            decryptCredential(value);
            return value;
        }
        String plaintext = decryptClientPayload(value);
        if (plaintext == null) {
            throw new DataRoomException("凭据解密失败，请检查 RSA 密钥配置");
        }
        return encryptCredential(plaintext);
    }

    /** 将数据源模型中的敏感字段转为新格式后持久化。 */
    public void protectDataSource(BaseDataSource dataSource) {
        if (dataSource instanceof RelationalDatasource relational) {
            relational.setPassword(protectClientCredential(relational.getPassword()));
        } else if (dataSource instanceof EsDatasource es) {
            es.setPassword(protectClientCredential(es.getPassword()));
            es.setBearerToken(protectClientCredential(es.getBearerToken()));
            es.setApiKey(protectClientCredential(es.getApiKey()));
        } else if (dataSource instanceof MqttDatasource mqtt) {
            mqtt.setPassword(protectClientCredential(mqtt.getPassword()));
        } else if (dataSource instanceof HttpDatasource http && http.getHeaderList() != null) {
            protectHttpHeaders(http.getHeaderList());
        }
    }

    /** 解密数据源模型中的敏感字段；旧裸 RSA 密文在迁移期间仍可读取。 */
    public void decryptDataSource(BaseDataSource dataSource) {
        if (dataSource instanceof RelationalDatasource relational) {
            relational.setPassword(decryptCredential(relational.getPassword()));
        } else if (dataSource instanceof EsDatasource es) {
            es.setPassword(decryptCredential(es.getPassword()));
            es.setBearerToken(decryptCredential(es.getBearerToken()));
            es.setApiKey(decryptCredential(es.getApiKey()));
        } else if (dataSource instanceof MqttDatasource mqtt) {
            mqtt.setPassword(decryptCredential(mqtt.getPassword()));
        } else if (dataSource instanceof HttpDatasource http && http.getHeaderList() != null) {
            for (KeyVal header : http.getHeaderList()) {
                if (header != null && Boolean.TRUE.equals(header.getEncrypted())) {
                    header.setVal(decryptCredential(header.getVal()));
                }
            }
        }
    }

    /** 保护数据集 HTTP 请求头中标记为加密的字段。 */
    public void protectHttpHeaders(Iterable<KeyVal> headers) {
        if (headers == null) {
            return;
        }
        for (KeyVal header : headers) {
            if (header != null && Boolean.TRUE.equals(header.getEncrypted())) {
                header.setVal(protectClientCredential(header.getVal()));
            }
        }
    }

    /** 用户密码单向哈希；每次调用生成独立随机盐。 */
    public String hashPassword(String plaintext) {
        if (plaintext == null) {
            throw new IllegalArgumentException("密码不能为空");
        }
        byte[] salt = new byte[PBKDF2_SALT_BYTES];
        secureRandom.nextBytes(salt);
        byte[] derived = derivePassword(plaintext, salt, PBKDF2_ITERATIONS);
        byte[] payload = new byte[salt.length + derived.length];
        System.arraycopy(salt, 0, payload, 0, salt.length);
        System.arraycopy(derived, 0, payload, salt.length, derived.length);
        return STORAGE_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(payload);
    }

    /** 校验新哈希或历史 RSA 密文密码。 */
    public boolean verifyPassword(String plaintext, String storedValue) {
        if (plaintext == null || StringUtils.isBlank(storedValue)) {
            return false;
        }
        if (storedValue.startsWith(STORAGE_PREFIX)) {
            try {
                byte[] payload = Base64.getUrlDecoder().decode(storedValue.substring(STORAGE_PREFIX.length()));
                if (payload.length != PBKDF2_SALT_BYTES + PBKDF2_KEY_BITS / 8) {
                    return false;
                }
                byte[] salt = java.util.Arrays.copyOfRange(payload, 0, PBKDF2_SALT_BYTES);
                byte[] expected = java.util.Arrays.copyOfRange(payload, PBKDF2_SALT_BYTES, payload.length);
                return MessageDigest.isEqual(expected, derivePassword(plaintext, salt, PBKDF2_ITERATIONS));
            } catch (IllegalArgumentException e) {
                log.error(ExceptionUtils.getStackTrace(e));
                return false;
            }
        }
        if (storedValue.startsWith(LEGACY_ENVELOPE_PREFIX)
                && !storedValue.startsWith(LEGACY_VERSIONED_PASSWORD_PREFIX)
                && !storedValue.startsWith(LEGACY_TYPED_PASSWORD_PREFIX)) {
            return false;
        }
        String legacyHashPrefix = storedValue.startsWith(LEGACY_TYPED_PASSWORD_PREFIX)
                ? LEGACY_TYPED_PASSWORD_PREFIX
                : storedValue.startsWith(LEGACY_VERSIONED_PASSWORD_PREFIX)
                    ? LEGACY_VERSIONED_PASSWORD_PREFIX
                    : storedValue.startsWith(PASSWORD_ALGORITHM_PREFIX) ? PASSWORD_ALGORITHM_PREFIX : null;
        if (legacyHashPrefix == null) {
            String legacyPlaintext = decryptLegacyRsa(storedValue, false);
            return legacyPlaintext != null && MessageDigest.isEqual(
                    plaintext.getBytes(StandardCharsets.UTF_8), legacyPlaintext.getBytes(StandardCharsets.UTF_8));
        }
        return verifyPbkdf2Password(plaintext,
                storedValue.substring(legacyHashPrefix.length()).split("\\$", -1));
    }

    private boolean verifyPbkdf2Password(String plaintext, String[] parts) {
        try {
            if (parts.length != 3) {
                return false;
            }
            int iterations = Integer.parseInt(parts[0]);
            if (iterations < 100_000 || iterations > 2_000_000) {
                return false;
            }
            byte[] salt = Base64.getUrlDecoder().decode(parts[1]);
            byte[] expected = Base64.getUrlDecoder().decode(parts[2]);
            if (salt.length != PBKDF2_SALT_BYTES || expected.length != PBKDF2_KEY_BITS / 8) {
                return false;
            }
            return MessageDigest.isEqual(expected, derivePassword(plaintext, salt, iterations));
        } catch (IllegalArgumentException e) {
            log.error(ExceptionUtils.getStackTrace(e));
            return false;
        }
    }

    public boolean needsPasswordUpgrade(String storedValue) {
        return storedValue == null
                || storedValue.startsWith(LEGACY_TYPED_PASSWORD_PREFIX)
                || storedValue.startsWith(LEGACY_VERSIONED_PASSWORD_PREFIX)
                || storedValue.startsWith(PASSWORD_ALGORITHM_PREFIX)
                || !storedValue.startsWith(STORAGE_PREFIX);
    }

    private String decryptCompactAesCredential(String encodedPayload) {
        try {
            byte[] payload = Base64.getUrlDecoder().decode(encodedPayload);
            if (payload.length < GCM_NONCE_BYTES + GCM_TAG_BITS / 8) {
                throw new IllegalArgumentException("凭据密文格式无效");
            }
            byte[] nonce = java.util.Arrays.copyOfRange(payload, 0, GCM_NONCE_BYTES);
            byte[] ciphertext = java.util.Arrays.copyOfRange(payload, GCM_NONCE_BYTES, payload.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), new GCMParameterSpec(GCM_TAG_BITS, nonce));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            log.error(ExceptionUtils.getStackTrace(e));
            throw new DataRoomException("凭据解密失败，请检查密文和部署密钥", e);
        }
    }

    private String decryptLegacyAesCredential(String payload) {
        try {
            String[] parts = payload.split(":", -1);
            if (parts.length != 2) {
                throw new IllegalArgumentException("凭据密文格式无效");
            }
            Base64.Decoder decoder = Base64.getUrlDecoder();
            byte[] nonce = decoder.decode(parts[0]);
            byte[] ciphertext = decoder.decode(parts[1]);
            if (nonce.length != GCM_NONCE_BYTES || ciphertext.length < GCM_TAG_BITS / 8) {
                throw new IllegalArgumentException("凭据密文格式无效");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), new GCMParameterSpec(GCM_TAG_BITS, nonce));
            return new String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            log.error(ExceptionUtils.getStackTrace(e));
            throw new DataRoomException("凭据解密失败，请检查密文和部署密钥", e);
        }
    }

    private String decryptLegacyRsa(String ciphertext, boolean failOnError) {
        // 兼容期间沿用部署当前 RSA 私钥读取旧数据；迁移期间不要轮换此密钥。
        String privateKey = config.getPrivateKey();
        if (StringUtils.isBlank(privateKey)) {
            if (failOnError) {
                throw new DataRoomException("未配置历史 RSA 私钥，无法读取旧凭据");
            }
            return null;
        }
        String plaintext = RsaUtils.decryptByPrivateKey(ciphertext, privateKey);
        if (plaintext == null && failOnError) {
            throw new DataRoomException("历史 RSA 凭据解密失败");
        }
        return plaintext;
    }

    private SecretKeySpec encryptionKey() {
        String configuredKey = config.getEncryptionKey();
        if (StringUtils.isBlank(configuredKey)) {
            throw new DataRoomException("未配置 dataroom.encryption-key，无法处理数据源凭据");
        }
        try {
            byte[] key = Base64.getDecoder().decode(configuredKey);
            if (key.length != AES_KEY_BYTES) {
                throw new IllegalArgumentException("AES 主密钥必须为 Base64 编码的 32 字节");
            }
            return new SecretKeySpec(key, "AES");
        } catch (IllegalArgumentException e) {
            log.error(ExceptionUtils.getStackTrace(e));
            throw new DataRoomException("dataroom.encryption-key 配置无效", e);
        }
    }

    private byte[] derivePassword(String plaintext, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(plaintext.toCharArray(), salt, iterations, PBKDF2_KEY_BITS);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            log.error(ExceptionUtils.getStackTrace(e));
            throw new DataRoomException("密码哈希计算失败", e);
        } finally {
            spec.clearPassword();
        }
    }
}
