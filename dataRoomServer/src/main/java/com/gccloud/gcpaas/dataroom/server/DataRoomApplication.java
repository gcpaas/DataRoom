package com.gccloud.gcpaas.dataroom.server;

import com.gccloud.gcpaas.dataroom.core.bean.Rsa;
import com.gccloud.gcpaas.dataroom.core.util.RsaUtils;
import io.jsonwebtoken.Jwts;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.Arrays;
import java.util.Base64;

@SpringBootApplication(scanBasePackages = "com.gccloud.gcpaas", excludeName = "org.springframework.boot.mongodb.autoconfigure.MongoAutoConfiguration")
@MapperScan("com.gccloud.gcpaas.dataroom.core.mapper")
public class DataRoomApplication {

    public static void main(String[] args) {
        if (Arrays.asList(args).contains("--generateKey")) {
            printGeneratedKeys();
            return;
        }
        SpringApplication.run(DataRoomApplication.class, args);
    }

    private static void printGeneratedKeys() {
        Rsa rsa = RsaUtils.generateRsaKeyPair();
        if (rsa == null) {
            throw new IllegalStateException("生成 RSA 密钥对失败");
        }
        String secret = Base64.getEncoder().encodeToString(Jwts.SIG.HS512.key().build().getEncoded());
        System.out.println("DATAROOM_RSA_PUBLIC_KEY=" + rsa.getPublicKey());
        System.out.println("DATAROOM_RSA_PRIVATE_KEY=" + rsa.getPrivateKey());
        System.out.println("DATAROOM_JWT_SECRET=" + secret);
    }
}
