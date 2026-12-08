# DataRoom 3.5.0 默认配置包含硬编码的 HS256 JWT 签名密钥

## 摘要

DataRoom 的默认后端配置包含固定的 `dataroom.jwt.secret`。应用使用该值对本地登录 JWT 进行 HS256 签名和验签。沿用公开默认值的部署会共享同一签名密钥。当前代码还使用服务端令牌缓存做二次检查，因此本报告未确认仅凭默认密钥即可绕过登录。

## 已确认的受影响范围

- 项目 `gcpaas/DataRoom`，版本 `3.5.0`，已核查上游 `master` 提交 [`7b1b380a`](https://github.com/gcpaas/DataRoom/commit/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6)。
- 该提交的发布脚本会将应用 YAML 复制到部署包。检查从上游 `707c7d4a` 本地构建的 `linux/amd64` 镜像，确认镜像内 `/opt/gcpaas/dataRoom/config/application-base.yml` 包含与源码一致的默认密钥。未覆盖默认值的部署适用上述发现。更早版本、其他构建及官方 Docker Hub 标签仍请维护者核对。 [基线提交](https://github.com/gcpaas/DataRoom/commit/707c7d4a444d25820bfe04c12938738076db9baf) · [发布脚本](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/scripts/release.sh#L103-L105)

## 技术细节和核对方式

1. 默认配置在 `dataroom.jwt` 下指定 HS256，且 `secret` 是固定值。 [默认配置](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/dataRoomServer/src/main/resources/application-base.yml#L121-L126)
2. `TokenService.createToken` 使用该配置对包含账号和 `tid` 的 JWT 签名，并将签发的完整令牌存入进程内缓存。 [签发和缓存](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/dataRoomServer/src/main/java/com/gccloud/gcpaas/dataroom/core/user/service/TokenService.java#L47-L58)
3. `TokenService.getAccountFromToken` 使用相同密钥验签，再按 `tid` 查询缓存并比较收到的完整令牌。验签通过但缓存不匹配时返回认证失败。 [验签与缓存检查](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/dataRoomServer/src/main/java/com/gccloud/gcpaas/dataroom/core/user/service/TokenService.java#L61-L72)
4. 在核对的源码中，本地签发者的登录令牌由 `ShiroAuthRealm` 交给上述检查，随后还会检查关联账号的状态。未发现另一条对本地 JWT 只验签便授予登录身份的源码路径。 [本地 JWT 鉴权](https://github.com/gcpaas/DataRoom/blob/7b1b380abe823b6e161dbd3c2fe34dad2d7eefc6/dataRoomServer/src/main/java/com/gccloud/gcpaas/dataroom/core/shiro/ShiroAuthRealm.java#L111-L129)

## 隔离验证结果

从基线镜像提取应用的 `TokenService` 字节码及其依赖，在禁网的一次性容器中直接运行。所有测试均使用合成账号、随机生成的 HS256 密钥和应用正常签发的测试令牌。以下结果验证了服务层行为。


| 测试场景                         | 实测结果                                                                 |
| -------------------------------- | ------------------------------------------------------------------------ |
| 正常签发两个会话                 | 两个会话均通过认证检查。                                                 |
| 撤销其中一个会话                 | 被撤销令牌的签名仍能通过独立验签，但服务拒绝该令牌。另一个会话保持有效。 |
| 轮换签名密钥，保留原缓存         | 已缓存的旧令牌因签名不匹配被拒绝。应用用新密钥签发的会话通过检查。       |
| 保留当前密钥，重新初始化令牌缓存 | 有效签名的旧会话因缓存清空而被拒绝。重新签发的会话通过检查。             |

还检查了本地包含修复的镜像，确认其打包配置已改为引用外部环境变量 `DATAROOM_JWT_SECRET`。

## 影响与验证边界

在保留默认配置的部署中，签名密钥的机密性已经丧失，HS256 签名本身无法区分应用与持有该密钥的第三方。服务层实测表明，应用还要求存在匹配的签发记录。本次验证覆盖了源码、镜像内容和服务层行为，未验证任何 HTTP 入口的身份冒用、账户接管或登录绕过，也未使用真实用户数据。请维护者核对其他受支持的版本和部署是否有省略签发记录检查的认证入口，并据此判断实际影响。

建议关联 [CWE-321](https://cwe.mitre.org/data/definitions/321.html)。是否为此发现单独申请 CVE，建议在验证受支持部署的实际安全影响后决定。

## 建议修复

- 移除公开默认值，从部署环境或外部密钥存储注入独立的随机密钥。缺失或不满足所选算法要求时，应用应在启动时给出配置错误，日志中避免输出密钥值。
- 为使用默认值的部署轮换密钥，并通知用户重新登录。保留服务端签发记录校验，增加缺失或无效配置的回归测试。

希望维护者协助核实受影响版本和认证入口，并协调发布修复及部署迁移说明。
