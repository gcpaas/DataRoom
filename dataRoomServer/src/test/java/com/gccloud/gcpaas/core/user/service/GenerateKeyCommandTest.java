package com.gccloud.gcpaas.core.user.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import com.gccloud.gcpaas.dataroom.core.util.RsaUtils;
import com.gccloud.gcpaas.dataroom.server.DataRoomApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.util.Base64;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(OutputCaptureExtension.class)
class GenerateKeyCommandTest {
    @Test
    void generatesUsableKeysWithoutStartingSpring(CapturedOutput output) {
        DataRoomApplication.main(new String[]{"--generateKey"});
        List<String> lines = output.getOut().lines().toList();
        assertEquals(3, lines.size());
        String publicKey = value(lines.get(0), "DATAROOM_RSA_PUBLIC_KEY=");
        String privateKey = value(lines.get(1), "DATAROOM_RSA_PRIVATE_KEY=");
        String jwtKey = value(lines.get(2), "DATAROOM_JWT_SECRET=");
        var key = Keys.hmacShaKeyFor(Base64.getDecoder().decode(jwtKey));
        String token = Jwts.builder().subject("test").signWith(key).compact();
        assertEquals("test", Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload().getSubject());
        assertEquals("test", RsaUtils.decryptByPrivateKey(RsaUtils.encryptByPublicKey("test", publicKey), privateKey));
    }

    private static String value(String line, String prefix) {
        assertTrue(line.startsWith(prefix));
        return line.substring(prefix.length());
    }
}
