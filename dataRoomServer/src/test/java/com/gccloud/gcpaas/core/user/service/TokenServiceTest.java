package com.gccloud.gcpaas.core.user.service;

import com.gccloud.gcpaas.dataroom.core.config.DataRoomConfig;
import com.gccloud.gcpaas.dataroom.core.exception.DataRoomException;
import com.gccloud.gcpaas.dataroom.core.user.service.TokenService;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TokenServiceTest {

    @Test
    void removeTokenInvalidatesCachedToken() {
        String signingSecret = Base64.getEncoder().encodeToString(Jwts.SIG.HS256.key().build().getEncoded());
        TokenService tokenService = tokenServiceWithSecret(signingSecret);
        tokenService.init();
        String token = tokenService.createToken("alice");

        assertEquals("alice", tokenService.getAccountFromToken(token));

        tokenService.removeToken(token);

        DataRoomException exception = assertThrows(
                DataRoomException.class,
                () -> tokenService.getAccountFromToken(token)
        );
        assertEquals(401, exception.getCode());
    }

    @Test
    void initRejectsMissingMalformedAndShortSigningSecrets() {
        assertThrows(IllegalStateException.class, tokenServiceWithSecret(null)::init);
        assertThrows(IllegalStateException.class, tokenServiceWithSecret("not standard base64!")::init);

        String shortSecret = Base64.getEncoder().encodeToString(new byte[31]);
        assertThrows(IllegalStateException.class, tokenServiceWithSecret(shortSecret)::init);
    }

    @Test
    void initRejectsSigningSecretWithOnlyOneDistinctByte() {
        byte[] repeatedBytes = new byte[32];
        Arrays.fill(repeatedBytes, (byte) 0x5a);
        String secret = Base64.getEncoder().encodeToString(repeatedBytes);
        assertThrows(IllegalStateException.class, tokenServiceWithSecret(secret)::init);
    }

    private TokenService tokenServiceWithSecret(String secret) {
        DataRoomConfig dataRoomConfig = new DataRoomConfig();
        dataRoomConfig.getJwt().setIssuer("dataroom-test");
        dataRoomConfig.getJwt().setSecret(secret);
        TokenService tokenService = new TokenService();
        ReflectionTestUtils.setField(tokenService, "dataRoomConfig", dataRoomConfig);
        return tokenService;
    }
}
