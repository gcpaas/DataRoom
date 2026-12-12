package com.gccloud.gcpaas.core.user.service;

import com.gccloud.gcpaas.dataroom.core.config.DataRoomConfig;
import com.gccloud.gcpaas.dataroom.core.exception.DataRoomException;
import com.gccloud.gcpaas.dataroom.core.user.service.TokenService;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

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
    void initOnlyRequiresANonBlankSecret() {
        for (String secret : new String[]{null, "", " "}) {
            assertThrows(IllegalStateException.class, tokenServiceWithSecret(secret)::init);
        }
        tokenServiceWithSecret("not base64!").init();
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
