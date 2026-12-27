-- DataRoom Plus 数据库表结构
-- MySQL 8.0+

-- ----------------------------
-- 数据源表
-- ----------------------------
CREATE TABLE IF NOT EXISTS `dr_data_source`
(
    `id`               VARCHAR(50)  NOT NULL COMMENT '主键',
    `name`             VARCHAR(255) NOT NULL COMMENT '名称',
    `code`             VARCHAR(100) DEFAULT NULL COMMENT '编码',
    `data_source_type` VARCHAR(50)  NOT NULL COMMENT '数据源类型',
    `data_source`      LONGTEXT     DEFAULT NULL COMMENT '数据源配置',
    `create_date`      DATETIME     DEFAULT NULL COMMENT '创建时间',
    `create_user`      VARCHAR(50)  DEFAULT NULL COMMENT '创建人',
    `update_date`      DATETIME     DEFAULT NULL COMMENT '更新时间',
    `update_user`      VARCHAR(50)  DEFAULT NULL COMMENT '更新人',
    `tenant_code`      VARCHAR(50)  DEFAULT NULL COMMENT '租户编码',
    `del_flag`         VARCHAR(1)   DEFAULT '0' COMMENT '删除标识(0：正常，1：删除)',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_code` (`code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据源表';

-- ----------------------------
-- 数据集表
-- ----------------------------
CREATE TABLE IF NOT EXISTS `dr_dataset`
(
    `id`               VARCHAR(50)  NOT NULL COMMENT '主键',
    `data_source_code` VARCHAR(100) DEFAULT NULL COMMENT '数据源编码',
    `name`             VARCHAR(255) DEFAULT NULL COMMENT '名称',
    `code`             VARCHAR(100) DEFAULT NULL COMMENT '编码',
    `dataset_type`     VARCHAR(50)  DEFAULT NULL COMMENT '数据集类型',
    `parent_code`      VARCHAR(100) DEFAULT NULL COMMENT '所属目录编码',
    `dataset`          LONGTEXT     DEFAULT NULL COMMENT '数据集配置',
    `input_list`       LONGTEXT     DEFAULT NULL COMMENT '入参列表',
    `output_list`      LONGTEXT     DEFAULT NULL COMMENT '出参列表',
    `create_date`      DATETIME     DEFAULT NULL COMMENT '创建时间',
    `create_user`      VARCHAR(50)  DEFAULT NULL COMMENT '创建人',
    `update_date`      DATETIME     DEFAULT NULL COMMENT '更新时间',
    `update_user`      VARCHAR(50)  DEFAULT NULL COMMENT '更新人',
    `tenant_code`      VARCHAR(50)  DEFAULT NULL COMMENT '租户编码',
    `del_flag`         VARCHAR(1)   DEFAULT '0' COMMENT '删除标识(0：正常，1：删除)',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_dataset_code` (`code`),
    KEY `idx_dataset_parent_code` (`parent_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='数据集表';

-- ----------------------------
-- 地图表
-- ----------------------------
CREATE TABLE IF NOT EXISTS `dr_map`
(
    `id`                VARCHAR(50)  NOT NULL COMMENT '主键',
    `name`              VARCHAR(255) DEFAULT NULL COMMENT '地图名称',
    `code`              VARCHAR(100) DEFAULT NULL COMMENT '编码',
    `parent_code`       VARCHAR(100) DEFAULT NULL COMMENT '父级地图编码',
    `level`             INT          DEFAULT NULL COMMENT '地图级别 0-世界 1-国家 2-省 3-市 4-区县',
    `geo_json`          LONGTEXT     DEFAULT NULL COMMENT 'geo地图数据json',
    `uploaded_geo_json` INT          DEFAULT NULL COMMENT '是否已上传geoJson 0-否 1-是',
    `create_date`       DATETIME     DEFAULT NULL COMMENT '创建时间',
    `create_user`       VARCHAR(50)  DEFAULT NULL COMMENT '创建人',
    `update_date`       DATETIME     DEFAULT NULL COMMENT '更新时间',
    `update_user`       VARCHAR(50)  DEFAULT NULL COMMENT '更新人',
    `tenant_code`       VARCHAR(50)  DEFAULT NULL COMMENT '租户编码',
    `del_flag`          VARCHAR(1)   DEFAULT '0' COMMENT '删除标识(0：正常，1：删除)',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_map_code` (`code`),
    KEY `idx_map_parent_code` (`parent_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='地图表';

-- ----------------------------
-- 页面表
-- ----------------------------
CREATE TABLE IF NOT EXISTS `dr_page`
(
    `id`          VARCHAR(50)  NOT NULL COMMENT '主键',
    `name`        VARCHAR(255) DEFAULT NULL COMMENT '页面名称',
    `code`        VARCHAR(100) DEFAULT NULL COMMENT '页面编码',
    `page_type`   VARCHAR(50)  DEFAULT 'page' COMMENT '页面类型',
    `parent_code` VARCHAR(100) DEFAULT 'root' COMMENT '所属目录编码',
    `remark`      VARCHAR(500) DEFAULT NULL COMMENT '页面描述',
    `thumbnail`   VARCHAR(500) DEFAULT NULL COMMENT '封面地址',
    `page_status` VARCHAR(50)  DEFAULT 'design' COMMENT '页面状态',
    `create_date` DATETIME     DEFAULT NULL COMMENT '创建时间',
    `create_user` VARCHAR(50)  DEFAULT NULL COMMENT '创建人',
    `update_date` DATETIME     DEFAULT NULL COMMENT '更新时间',
    `update_user` VARCHAR(50)  DEFAULT NULL COMMENT '更新人',
    `tenant_code` VARCHAR(50)  DEFAULT NULL COMMENT '租户编码',
    `del_flag`    VARCHAR(1)   DEFAULT '0' COMMENT '删除标识(0：正常，1：删除)',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_page_code` (`code`),
    KEY `idx_page_type` (`page_type`),
    KEY `idx_page_parent_code` (`parent_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='页面表';

-- ----------------------------
-- 页面分享表
-- ----------------------------
CREATE TABLE IF NOT EXISTS `dr_page_share`
(
    `id`           VARCHAR(50)  NOT NULL COMMENT '主键',
    `page_code`    VARCHAR(100) DEFAULT NULL COMMENT '页面编码',
    `page_type`    VARCHAR(50)  DEFAULT 'page' COMMENT '页面类型',
    `token`        VARCHAR(200) DEFAULT NULL COMMENT '分享token',
    `enabled`      TINYINT(1)   DEFAULT 1 COMMENT '是否启用',
    `expire_time`  DATETIME     DEFAULT NULL COMMENT '过期时间',
    `ip_whitelist` LONGTEXT     DEFAULT NULL COMMENT 'IP白名单',
    `create_date`  DATETIME     DEFAULT NULL COMMENT '创建时间',
    `create_user`  VARCHAR(50)  DEFAULT NULL COMMENT '创建人',
    `update_date`  DATETIME     DEFAULT NULL COMMENT '更新时间',
    `update_user`  VARCHAR(50)  DEFAULT NULL COMMENT '更新人',
    `tenant_code`  VARCHAR(50)  DEFAULT NULL COMMENT '租户编码',
    `del_flag`     VARCHAR(1)   DEFAULT '0' COMMENT '删除标识(0：正常，1：删除)',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_page_share_page_code` (`page_code`),
    KEY `idx_page_share_token` (`token`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='页面分享表';

-- ----------------------------
-- 中转态页面表（历史记录、快照）
-- ----------------------------
CREATE TABLE IF NOT EXISTS `dr_page_stage`
(
    `id`          VARCHAR(50)  NOT NULL COMMENT '主键',
    `page_code`   VARCHAR(100) DEFAULT NULL COMMENT '页面编码',
    `remark`      VARCHAR(500) DEFAULT NULL COMMENT '说明',
    `page_status` VARCHAR(50)  DEFAULT 'design' COMMENT '页面状态',
    `page_type`   VARCHAR(50)  DEFAULT NULL COMMENT '页面类型',
    `page_config` LONGTEXT     DEFAULT NULL COMMENT '页面配置',
    `create_date` DATETIME     DEFAULT NULL COMMENT '创建时间',
    `create_user` VARCHAR(50)  DEFAULT NULL COMMENT '创建人',
    `update_date` DATETIME     DEFAULT NULL COMMENT '更新时间',
    `update_user` VARCHAR(50)  DEFAULT NULL COMMENT '更新人',
    `tenant_code` VARCHAR(50)  DEFAULT NULL COMMENT '租户编码',
    `del_flag`    VARCHAR(1)   DEFAULT '0' COMMENT '删除标识(0：正常，1：删除)',
    PRIMARY KEY (`id`),
    KEY `idx_page_stage_code` (`page_code`),
    KEY `idx_page_stage_status` (`page_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='中转态页面表';

-- ----------------------------
-- 资源表
-- ----------------------------
CREATE TABLE IF NOT EXISTS `dr_resource`
(
    `id`            VARCHAR(50)  NOT NULL COMMENT '主键',
    `name`          VARCHAR(255) DEFAULT NULL COMMENT '名称',
    `original_name` VARCHAR(255) DEFAULT NULL COMMENT '原始名称',
    `resource_type` VARCHAR(50)  DEFAULT NULL COMMENT '资源类型',
    `parent_code`   VARCHAR(100) DEFAULT NULL COMMENT '上级目录',
    `path`          VARCHAR(500) DEFAULT NULL COMMENT '存储的路径',
    `url`           VARCHAR(500) DEFAULT NULL COMMENT '访问地址',
    `thumbnail`     VARCHAR(500) DEFAULT NULL COMMENT '缩略图、封面地址',
    `size`          INT          DEFAULT NULL COMMENT '文件大小（单位：KB）',
    `remark`        VARCHAR(500) DEFAULT NULL COMMENT '描述',
    `config`        LONGTEXT     DEFAULT NULL COMMENT '模型个性化配置（JSON）',
    `create_date`   DATETIME     DEFAULT NULL COMMENT '创建时间',
    `create_user`   VARCHAR(50)  DEFAULT NULL COMMENT '创建人',
    `update_date`   DATETIME     DEFAULT NULL COMMENT '更新时间',
    `update_user`   VARCHAR(50)  DEFAULT NULL COMMENT '更新人',
    `tenant_code`   VARCHAR(50)  DEFAULT NULL COMMENT '租户编码',
    `del_flag`      VARCHAR(1)   DEFAULT '0' COMMENT '删除标识(0：正常，1：删除)',
    PRIMARY KEY (`id`),
    KEY `idx_resource_parent_code` (`parent_code`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='资源表';

-- ----------------------------
-- 操作日志表
-- ----------------------------
-- 旧版本表不包含 operation_summary，升级时允许一次性重建；新版本表重复初始化时保留数据。
SET @dr_operation_log_upgrade_sql = (
    SELECT IF(
        EXISTS (
            SELECT 1
            FROM information_schema.columns
            WHERE table_schema = DATABASE()
              AND table_name = 'dr_operation_log'
              AND column_name = 'operation_summary'
        ),
        'SELECT 1',
        'DROP TABLE IF EXISTS `dr_operation_log`'
    )
);
PREPARE dr_operation_log_upgrade_stmt FROM @dr_operation_log_upgrade_sql;
EXECUTE dr_operation_log_upgrade_stmt;
DEALLOCATE PREPARE dr_operation_log_upgrade_stmt;

CREATE TABLE IF NOT EXISTS `dr_operation_log`
(
    `id`                    VARCHAR(50)  NOT NULL COMMENT '主键',
    `trace_id`              VARCHAR(128) DEFAULT NULL COMMENT '链路标识',
    `operator_id`           VARCHAR(64)  DEFAULT NULL COMMENT '操作者ID',
    `operator_name`         VARCHAR(128) DEFAULT NULL COMMENT '操作者名称',
    `operator_role`         VARCHAR(255) DEFAULT NULL COMMENT '操作者角色',
    `operation_summary`     VARCHAR(512) DEFAULT NULL COMMENT '操作说明',
    `operation_description` VARCHAR(512) DEFAULT NULL COMMENT '操作描述',
    `business_module`       VARCHAR(255) DEFAULT NULL COMMENT '业务模块',
    `request_uri`           VARCHAR(512) DEFAULT NULL COMMENT '请求地址',
    `request_method`        VARCHAR(16)  DEFAULT NULL COMMENT '请求方法',
    `client_ip`             VARCHAR(64)  DEFAULT NULL COMMENT '客户端IP',
    `user_agent`            VARCHAR(512) DEFAULT NULL COMMENT 'User-Agent',
    `content_type`          VARCHAR(128) DEFAULT NULL COMMENT '内容类型',
    `query_params`          LONGTEXT     DEFAULT NULL COMMENT '查询参数',
    `request_body`          LONGTEXT     DEFAULT NULL COMMENT '请求体',
    `result_status`         VARCHAR(32)  DEFAULT NULL COMMENT '执行结果',
    `response_code`         INT          DEFAULT NULL COMMENT '响应码',
    `response_message`      VARCHAR(512) DEFAULT NULL COMMENT '响应消息',
    `exception_type`        VARCHAR(255) DEFAULT NULL COMMENT '异常类型',
    `exception_stack`       LONGTEXT     DEFAULT NULL COMMENT '异常堆栈',
    `request_time`          DATETIME     DEFAULT NULL COMMENT '请求时间',
    `duration_ms`           BIGINT       DEFAULT NULL COMMENT '总耗时',
    `create_date`           DATETIME     DEFAULT NULL COMMENT '创建时间',
    `create_user`           VARCHAR(50)  DEFAULT NULL COMMENT '创建人',
    `update_date`           DATETIME     DEFAULT NULL COMMENT '更新时间',
    `update_user`           VARCHAR(50)  DEFAULT NULL COMMENT '更新人',
    `tenant_code`           VARCHAR(50)  DEFAULT NULL COMMENT '租户编码',
    `del_flag`              VARCHAR(1)   DEFAULT '0' COMMENT '删除标识(0：正常，1：删除)',
    PRIMARY KEY (`id`),
    KEY `idx_operation_log_request_time` (`request_time`),
    KEY `idx_operation_log_business_module` (`business_module`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='操作日志表';

-- ----------------------------
-- 用户表
-- ----------------------------
CREATE TABLE IF NOT EXISTS `dr_user`
(
    `id`                 VARCHAR(50)  NOT NULL COMMENT '主键',
    `account`            VARCHAR(100) NOT NULL COMMENT '账号',
    `username`           VARCHAR(100) NOT NULL COMMENT '用户名',
    `password`           VARCHAR(500) NOT NULL COMMENT '密码',
    `phone`              VARCHAR(20)  DEFAULT NULL COMMENT '联系电话',
    `role`               VARCHAR(200) DEFAULT NULL COMMENT '角色编码，多个用逗号分隔',
    `status`             VARCHAR(20)  DEFAULT 'NORMAL' COMMENT '状态：NORMAL-正常 LOCKED-锁定 DISABLED-禁用 PASSWORD_EXPIRED-密码过期',
    `login_fail_count`   INT          DEFAULT 0 COMMENT '连续登录密码错误次数',
    `login_locked_until` DATETIME     DEFAULT NULL COMMENT '登录锁定截止时间',
    `expire_date`        DATETIME     DEFAULT NULL COMMENT '有效期截止时间，NULL表示永久有效',
    `create_date`        DATETIME     DEFAULT NULL COMMENT '创建时间',
    `create_user`        VARCHAR(50)  DEFAULT NULL COMMENT '创建人',
    `update_date`        DATETIME     DEFAULT NULL COMMENT '更新时间',
    `update_user`        VARCHAR(50)  DEFAULT NULL COMMENT '更新人',
    `tenant_code`        VARCHAR(50)  DEFAULT NULL COMMENT '租户编码',
    `del_flag`           VARCHAR(1)   DEFAULT '0' COMMENT '删除标识(0：正常，1：删除)',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_account` (`account`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户表';

-- ----------------------------
-- 用户表初始数据
-- 仅当对应 account 不存在时插入，避免重复初始化
-- ----------------------------
INSERT INTO `dr_user` (`id`, `account`, `username`, `password`, `role`, `status`, `tenant_code`, `del_flag`)
SELECT '1', 'admin', '管理员', 'mtl8l4fQr6laQ9qETcol8dNjAuKroZUB7KqLnHIAIrcrdft+5A16oSOTDRKJSln3FhOjHNZcchO7hQ815M2OFWfVogakKVKZb4U+dP9TZ9WMg3/i5wLCRLTZQW2cpb5zD9gFjsIQ3vDeTnR+fS12HWqgBZ+npyAS80FdAYyNsuHGzTQPn8lIAnZf5qTjd6X15H9MrEz5HtjHGOfpdcTJm9796mPNllyccjhegESrfkf7EHxG1ONCR2MdkEL2MypbQpzDhFpyOl/AGbXJLEwkGa7DVmnps96/AFYDUJdX8sqm+YjEstlC491g5ALhvkD/N7AVkyhwx4Ynjgn0Toj3vg==', 'manager,developer,sharer', 'NORMAL', 'default', '0'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `dr_user` WHERE `account` = 'admin');

INSERT INTO `dr_user` (`id`, `account`, `username`, `password`, `role`, `status`, `tenant_code`, `del_flag`)
SELECT '2', 'developer', '开发者', 'K0LmVpWYPrDwtbaJ40v+xSRsK/g42UZRq+Et1KS8FMYTrC3fsR0n9C7HUTb0ngRLMUuN57KE2pX0vcAhWDB+/5XOiMBBmdmW1Zz5b9kP10Zcxf2aajqg0tVWB8VDkSAsVcj9q5Mdfozpn2Ms5Q61FMfIEFnN6DR67aOD9tczwAPJ/bZbu84PjqGeiKq2VevZHUOL/z1t6Zto4Ql53JliTroah7ZTsP5IiUf6lhX5Ckk2RrviB7KwmWq1CgVZ1JEcqj40ZB7IjKI6ZiPGwKVG188jgkPTXGgAfs0uLKs89OGUhxY1iL01aj7jcj/v80RoXJmWa5UJqWLGmtXfwqhqCQ==', 'developer,sharer', 'NORMAL', 'default', '0'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `dr_user` WHERE `account` = 'developer');

INSERT INTO `dr_user` (`id`, `account`, `username`, `password`, `role`, `status`, `tenant_code`, `del_flag`)
SELECT '3', 'sharer', '分享者', 'MQhucQR4QZwvLQHmOEbWeVP5hR+oJMZTBHLKcvksa5xsaGc+X6WAhvc4qctWvXdfKyRt1tUJaC5FArc4Q74+TVPaQhhn8a4K2UWb+Mm+35xPfiO7ZfWVRu9JoEDkxqnO92o0Bw/FDTfYz9OL0xdeYDYD8PN9x9DSlTNDuGE0bpyJqv6ZlgT79vzEG/iTUJN7u6QS71kV/7yJFJ0hm1CgSBvaa9X3q+5N0eD+P7q4UFNaFqTmuytc/5/OnHUDQJq6bvEsM+mV6HIEp+LXF2hqw7GJtoFc+5VZTiKn4PVGG7DBxh9rR7GbdS+Uhdnta6QO9sGbl3rQclUk+ObgiwUTnA==', 'sharer', 'NORMAL', 'default', '0'
FROM DUAL
WHERE NOT EXISTS (SELECT 1 FROM `dr_user` WHERE `account` = 'sharer');

-- Agent对话任务增量升级脚本，适用于MySQL 8.0+，可重复执行。
-- 执行前必须先备份 dr_agent_task 的结构和全部数据；本升级会永久删除 page_code/page_name/page_type 三列页面摘要。
-- 保留任务行、其他字段及 transcript 对话记录原文；不从 transcript 回填摘要，不删表、不清空数据。
-- MySQL DDL 可能隐式提交；失败或需要回滚时停止写入，并从备份恢复结构和数据，不能依赖事务回滚。
CREATE TABLE IF NOT EXISTS dr_agent_task (
    id VARCHAR(50) NOT NULL COMMENT '主键',
    thread_id VARCHAR(100) NOT NULL COMMENT 'AG-UI线程ID',
    title VARCHAR(100) NOT NULL COMMENT '任务标题',
    transcript LONGTEXT DEFAULT NULL COMMENT '对话记录JSON',
    create_date DATETIME DEFAULT NULL COMMENT '创建时间',
    create_user VARCHAR(50) DEFAULT NULL COMMENT '创建人',
    update_date DATETIME DEFAULT NULL COMMENT '更新时间',
    update_user VARCHAR(50) DEFAULT NULL COMMENT '更新人',
    tenant_code VARCHAR(50) DEFAULT NULL COMMENT '租户编码',
    del_flag VARCHAR(1) DEFAULT '0' COMMENT '删除标识(0：正常，1：删除)',
    PRIMARY KEY (id),
    CONSTRAINT uk_agent_task_thread UNIQUE (thread_id),
    INDEX idx_agent_task_user (create_user, del_flag)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='Agent对话任务表';

-- 仅针对当前数据库的固定列白名单生成 DDL，避免拼接外部输入；不存在的列跳过。
SET @dr_agent_task_drop_sql = IF(
    EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = DATABASE()
          AND table_name = 'dr_agent_task'
          AND column_name = 'page_code'
    ),
    'ALTER TABLE `dr_agent_task` DROP COLUMN `page_code`',
    'SELECT 1'
);
PREPARE dr_agent_task_drop_page_code FROM @dr_agent_task_drop_sql;
EXECUTE dr_agent_task_drop_page_code;
DEALLOCATE PREPARE dr_agent_task_drop_page_code;

SET @dr_agent_task_drop_sql = IF(
    EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = DATABASE()
          AND table_name = 'dr_agent_task'
          AND column_name = 'page_name'
    ),
    'ALTER TABLE `dr_agent_task` DROP COLUMN `page_name`',
    'SELECT 1'
);
PREPARE dr_agent_task_drop_page_name FROM @dr_agent_task_drop_sql;
EXECUTE dr_agent_task_drop_page_name;
DEALLOCATE PREPARE dr_agent_task_drop_page_name;

SET @dr_agent_task_drop_sql = IF(
    EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = DATABASE()
          AND table_name = 'dr_agent_task'
          AND column_name = 'page_type'
    ),
    'ALTER TABLE `dr_agent_task` DROP COLUMN `page_type`',
    'SELECT 1'
);
PREPARE dr_agent_task_drop_page_type FROM @dr_agent_task_drop_sql;
EXECUTE dr_agent_task_drop_page_type;
DEALLOCATE PREPARE dr_agent_task_drop_page_type;

-- 业务组件：仅新增表，可重复执行；升级前备份，失败后排除原因再执行。
CREATE TABLE IF NOT EXISTS dr_biz_component (
    id VARCHAR(50) NOT NULL PRIMARY KEY,
    code VARCHAR(50) NOT NULL UNIQUE COMMENT '组件或目录编码，删除后不复用',
    name VARCHAR(100) NOT NULL COMMENT '名称',
    kind VARCHAR(16) NOT NULL COMMENT 'directory 目录 / component 组件',
    parent_code VARCHAR(50) NOT NULL COMMENT '父目录编码，根目录 root',
    thumbnail VARCHAR(500) COMMENT '封面资源地址',
    draft LONGTEXT COMMENT '草稿：Vue 源码及配置 JSON',
    published LONGTEXT COMMENT '已发布定义 JSON',
    published_revision INT COMMENT '当前发布版本，空表示未发布',
    revision INT NOT NULL DEFAULT 0 COMMENT '编辑冲突检测版本',
    create_date DATETIME, create_user VARCHAR(100),
    update_date DATETIME, update_user VARCHAR(100),
    tenant_code VARCHAR(100) NOT NULL,
    del_flag CHAR(1) NOT NULL DEFAULT '0',
    INDEX idx_biz_parent (tenant_code, parent_code, del_flag)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='业务组件';
