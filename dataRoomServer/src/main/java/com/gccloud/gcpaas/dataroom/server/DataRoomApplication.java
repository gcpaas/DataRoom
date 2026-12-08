package com.gccloud.gcpaas.dataroom.server;

import com.gccloud.gcpaas.dataroom.core.bean.Rsa;
import com.gccloud.gcpaas.dataroom.core.util.RsaUtils;
import lombok.extern.slf4j.Slf4j;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@Slf4j
@SpringBootApplication(scanBasePackages = "com.gccloud.gcpaas", excludeName = "org.springframework.boot.mongodb.autoconfigure.MongoAutoConfiguration")
@MapperScan("com.gccloud.gcpaas.dataroom.core.mapper")
public class DataRoomApplication {

    public static void main(String[] args) {
        Rsa rsa = RsaUtils.generateRsaKeyPair();
        log.info("------------以下信息可用于配置文件参考，每次启动随机生成-----------\n");
        log.info("公钥: {} \n", rsa.getPublicKey());
        log.info("私钥: {} \n", rsa.getPrivateKey());
        SpringApplication.run(DataRoomApplication.class, args);
    }
}
