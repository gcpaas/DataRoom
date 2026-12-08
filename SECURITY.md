# DataRoom 3.5.0 随源码分发的 RSA 私钥可用于恢复已加密的用户密码和连接凭据

## 摘要

DataRoom 的默认后端配置包含一把固定的 RSA 私钥。前端构建时使用与它配对的公钥加密登录密码和部分连接凭据。后端会把用户密码以可逆密文保存到数据库，登录时再用同一把私钥解密并比较。使用公开默认私钥的部署中，取得这些密文的人可以恢复其中的明文。

## 已确认的受影响范围

- 项目 `gcpaas/DataRoom`，版本 `3.5.0`，已核查上游 `master` 提交 [`7b1b380a`](https://github.com/gcpaas/DataRoom/commit/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6)。
- 该提交的发布脚本会将应用 YAML 复制到部署包。使用该配置且未替换 RSA 密钥对的部署适用上述影响。更早版本、其他构建及官方 Docker 标签的范围仍请维护者核对。 [发布脚本](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/scripts/release.sh#L103-L105)

## 技术细节和核对方式

1. 默认配置中的 `dataroom.privateKey` 使用固定值。前端生产构建的 `VITE_RSA_PUBLIC_KEY` 与该私钥配对。 [后端配置](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/dataRoomServer/src/main/resources/application-base.yml#L90-L94) · [前端生产配置](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/dataRoomFront/.env.production#L14)
2. 登录页面加密输入的密码。后端先解密请求中的密码，再解密数据库中的密码字段，最后比较两份明文。创建和更新用户时，服务端会保存提交的密码密文。 [前端登录](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/dataRoomFront/src/dataRoom/login/Login.vue#L103-L117) · [后端登录](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/dataRoomServer/src/main/java/com/gccloud/gcpaas/dataroom/core/user/UserController.java#L87-L103) · [用户保存](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/dataRoomServer/src/main/java/com/gccloud/gcpaas/dataroom/core/user/service/UserService.java#L84-L90)
3. 同一配置项还用于解密 JDBC 连接密码、Elasticsearch 密码和 API 凭据、MQTT 连接密码，以及标记为加密的 HTTP 请求头。 [JDBC](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/dataRoomServer/src/main/java/com/gccloud/gcpaas/dataroom/core/dataset/service/SqlDatasetService.java#L93-L95) · [Elasticsearch](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/dataRoomServer/src/main/java/com/gccloud/gcpaas/dataroom/core/dataset/service/EsDatasetService.java#L146-L163) · [MQTT](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/dataRoomServer/src/main/java/com/gccloud/gcpaas/dataroom/core/datasource/service/MqttDatasourceConnectionService.java#L60-L62) · [HTTP 请求头](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/dataRoomServer/src/main/java/com/gccloud/gcpaas/dataroom/core/dataset/service/HttpDatasetService.java#L196-L205)

以上结论来自源码核对和生产前端公钥与默认后端私钥的配对检查。报告未使用任何真实用户密码、数据库备份或第三方部署数据。

## 影响与前提

成立条件是部署使用公开默认 RSA 密钥加密相关字段，且第三方能取得这些字段的密文，例如通过数据库备份泄露。影响包括恢复用户密码和部分连接凭据，进而可能导致凭据复用或访问外部数据系统。本报告未验证可以通过该问题直接从网络访问数据库，也未验证任何第三方部署受到影响。

建议关联 [CWE-321](https://cwe.mitre.org/data/definitions/321.html) 和 [CWE-257](https://cwe.mitre.org/data/definitions/257.html)。

## 建议修复

- 移除源码和发布产物中的默认 RSA 私钥。为每个部署提供独立密钥对，将私钥保存在服务端的受控配置中，并同步更新前端使用的公钥。
- 将用户密码改为带独立盐值的单向密码哈希，例如 Argon2id。为旧用户提供受控迁移或强制密码重置流程。
- 对仍需在运行时取回明文的连接凭据，使用按部署管理的密钥保护。轮换时覆盖既有数据库记录、部署初始化数据和备份中的旧密文，并安排受影响的外部凭据轮换。

希望维护者协助确认受影响版本、迁移方案及是否申请 CVE，并在修复与迁移指引准备好后协调披露。
