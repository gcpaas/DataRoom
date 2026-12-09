package com.gccloud.gcpaas.dataroom.core.user.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.gccloud.gcpaas.dataroom.core.config.DataRoomConfig;
import com.gccloud.gcpaas.dataroom.core.config.bean.Jwt;
import com.gccloud.gcpaas.dataroom.core.exception.DataRoomException;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class TokenService {

    @Resource
    private DataRoomConfig dataRoomConfig;
    /**
     * 缓存token
     */
    private static Cache<String, String> TOKEN_CACHE = null;

    @PostConstruct
    public void init() {
        validateSigningSecret();
        TOKEN_CACHE = Caffeine.newBuilder()
                .expireAfterWrite(dataRoomConfig.getJwt().getExpiration() + 60, TimeUnit.SECONDS)
                .maximumSize(1000)
                .build();
    }

    private void validateSigningSecret() {
        Jwt jwtConfig = dataRoomConfig.getJwt();
        String secret = jwtConfig.getSecret();
        if (StringUtils.isBlank(secret)) {
            throw new IllegalStateException("Set DATAROOM_JWT_SECRET to a Base64-encoded JWT signing key.");
        }
        SignatureAlgorithm algorithm = SignatureAlgorithm.forName(jwtConfig.getAlg());
        if (!algorithm.isHmac()) {
            throw new IllegalStateException("dataroom.jwt.alg must be an HMAC signing algorithm.");
        }
        byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(secret);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("DATAROOM_JWT_SECRET must use standard Base64 encoding.");
        }
        if (decoded.length < algorithm.getMinKeyLength() / Byte.SIZE) {
            throw new IllegalStateException("DATAROOM_JWT_SECRET is too short for the configured JWT signing algorithm.");
        }
        // Reject an obviously invalid key in which every byte has the same value.
        if (Arrays.equals(decoded, 0, decoded.length - 1, decoded, 1, decoded.length)) {
            throw new IllegalStateException("DATAROOM_JWT_SECRET must contain cryptographically random bytes.");
        }
    }

    /**
     * 生成指定用户的token
     *
     * @param username
     * @return
     */
    public String createToken(String username) {
        Jwt jwtConfig = dataRoomConfig.getJwt();
        Map<String, Object> claims = new HashMap<>(16);
        String tid = UUID.randomUUID().toString().replace("-", "");
        claims.put("account", username);
        claims.put("tid", tid);
        JwtBuilder builder = Jwts.builder().signWith(SignatureAlgorithm.forName(jwtConfig.getAlg()), jwtConfig.getSecret()).setClaims(claims).setIssuer(jwtConfig.getIssuer()).setIssuedAt(new Date()).setExpiration(new Date(System.currentTimeMillis() + jwtConfig.getExpiration() * 1000L));
        String id = IdWorker.getIdStr();
        builder.setId(id);
        String token = builder.compact();
        TOKEN_CACHE.put(tid, token);
        return token;
    }

    public String getAccountFromToken(String accessToken) {
        Jwt jwtConfig = dataRoomConfig.getJwt();
        Claims claims = Jwts.parser().setSigningKey(jwtConfig.getSecret()).build().parseClaimsJws(accessToken).getBody();
        String cachedToken = TOKEN_CACHE.getIfPresent(claims.get("tid").toString());
        if (!Objects.equals(accessToken, cachedToken)) {
            throw new DataRoomException("认证失败", 401);
        }
        // 解析token，然后获取用户相关信息
        String account = claims.get("account", String.class);
        if (StringUtils.isBlank(account)) {
            throw new DataRoomException("认证失败", 401);
        }
        return account;
    }

    /**
     * 删除指定token的缓存，使其立即失效。
     *
     * @param accessToken token
     */
    public void removeToken(String accessToken) {
        Jwt jwtConfig = dataRoomConfig.getJwt();
        Claims claims = Jwts.parser().setSigningKey(jwtConfig.getSecret()).build().parseClaimsJws(accessToken).getBody();
        String tid = claims.get("tid", String.class);
        if (StringUtils.isNotBlank(tid)) {
            TOKEN_CACHE.invalidate(tid);
        }
    }
}
