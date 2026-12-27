-- 业务组件：仅新增表，可重复执行；升级前备份，失败后排除原因再执行。
CREATE TABLE IF NOT EXISTS dr_biz_component (
    id VARCHAR(50) NOT NULL PRIMARY KEY,
    code VARCHAR(50) NOT NULL UNIQUE,
    name VARCHAR(100) NOT NULL,
    kind VARCHAR(16) NOT NULL,
    parent_code VARCHAR(50) NOT NULL,
    thumbnail VARCHAR(500),
    draft TEXT,
    published TEXT,
    published_revision INT,
    revision INT NOT NULL DEFAULT 0,
    create_date TIMESTAMP, create_user VARCHAR(100),
    update_date TIMESTAMP, update_user VARCHAR(100),
    tenant_code VARCHAR(100) NOT NULL,
    del_flag CHAR(1) NOT NULL DEFAULT '0'
);
COMMENT ON TABLE dr_biz_component IS '业务组件';
COMMENT ON COLUMN dr_biz_component.kind IS 'directory 目录 / component 组件';
COMMENT ON COLUMN dr_biz_component.parent_code IS '父目录编码，根目录 root';
COMMENT ON COLUMN dr_biz_component.draft IS '草稿：Vue 源码及配置 JSON';
COMMENT ON COLUMN dr_biz_component.published IS '已发布定义 JSON';
COMMENT ON COLUMN dr_biz_component.revision IS '编辑冲突检测版本';
CREATE INDEX IF NOT EXISTS idx_biz_parent ON dr_biz_component(tenant_code, parent_code, del_flag);
