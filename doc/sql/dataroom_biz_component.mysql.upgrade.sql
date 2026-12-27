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
