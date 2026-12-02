-- 建表脚本，同时兼容 H2(MySQL 模式) 与 MySQL，启动时自动执行

CREATE TABLE IF NOT EXISTS t_user (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    openid      VARCHAR(64)  NOT NULL,
    nickname    VARCHAR(64)  NOT NULL,
    avatar_url  VARCHAR(512),
    token       VARCHAR(64)  NOT NULL,
    status      TINYINT      NOT NULL DEFAULT 0,
    create_time DATETIME     NOT NULL,
    CONSTRAINT uk_user_openid UNIQUE (openid),
    CONSTRAINT uk_user_token UNIQUE (token)
);

CREATE TABLE IF NOT EXISTS t_recipe (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    name        VARCHAR(64)  NOT NULL,
    cover_url   VARCHAR(512),
    category    VARCHAR(32)  NOT NULL,
    ingredients TEXT,
    steps       TEXT,
    remark      VARCHAR(1000),
    public_flag      TINYINT NOT NULL DEFAULT 0,
    source_recipe_id BIGINT,
    source_author    VARCHAR(64),
    fork_count       INT     NOT NULL DEFAULT 0,
    audit_status     TINYINT NOT NULL DEFAULT 0,
    audit_remark     VARCHAR(200),
    favorite_count   INT     NOT NULL DEFAULT 0,
    images           TEXT,
    meal_types       VARCHAR(64),
    import_source    VARCHAR(32),
    source_text      TEXT,
    video_url        VARCHAR(512),
    deleted     TINYINT      NOT NULL DEFAULT 0,
    create_time DATETIME     NOT NULL,
    update_time DATETIME     NOT NULL,
    KEY idx_recipe_user (user_id)
);
-- 给已存在的旧库补字段。新库里这些字段建表时已有，下面几句会报"字段已存在"，
-- 由 spring.sql.init.continue-on-error=true 忽略（MySQL 不支持 ADD COLUMN IF NOT EXISTS）
ALTER TABLE t_recipe ADD COLUMN public_flag TINYINT NOT NULL DEFAULT 0;
ALTER TABLE t_recipe ADD COLUMN source_recipe_id BIGINT;
ALTER TABLE t_recipe ADD COLUMN source_author VARCHAR(64);
ALTER TABLE t_recipe ADD COLUMN fork_count INT NOT NULL DEFAULT 0;
ALTER TABLE t_recipe ADD COLUMN audit_status TINYINT NOT NULL DEFAULT 0;
ALTER TABLE t_recipe ADD COLUMN audit_remark VARCHAR(200);
ALTER TABLE t_user ADD COLUMN status TINYINT NOT NULL DEFAULT 0;
ALTER TABLE t_recipe ADD COLUMN favorite_count INT NOT NULL DEFAULT 0;
ALTER TABLE t_recipe ADD COLUMN images TEXT;
ALTER TABLE t_recipe ADD COLUMN meal_types VARCHAR(64);
ALTER TABLE t_recipe ADD COLUMN import_source VARCHAR(32);
ALTER TABLE t_recipe ADD COLUMN source_text TEXT;
ALTER TABLE t_recipe ADD COLUMN video_url VARCHAR(512);

CREATE TABLE IF NOT EXISTS t_meal (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    owner_id    BIGINT       NOT NULL,
    title       VARCHAR(64)  NOT NULL,
    meal_time   VARCHAR(64),
    remark      VARCHAR(500),
    status      VARCHAR(16)  NOT NULL,
    share_code  VARCHAR(32)  NOT NULL,
    notify_quota INT         NOT NULL DEFAULT 0,
    standing    TINYINT      NOT NULL DEFAULT 0,
    create_time DATETIME     NOT NULL,
    CONSTRAINT uk_meal_share_code UNIQUE (share_code)
);
-- 给旧库补字段，说明同上
ALTER TABLE t_meal ADD COLUMN notify_quota INT NOT NULL DEFAULT 0;
ALTER TABLE t_meal ADD COLUMN standing TINYINT NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS t_meal_recipe (
    id        BIGINT AUTO_INCREMENT PRIMARY KEY,
    meal_id   BIGINT NOT NULL,
    recipe_id BIGINT NOT NULL,
    CONSTRAINT uk_meal_recipe UNIQUE (meal_id, recipe_id)
);

CREATE TABLE IF NOT EXISTS t_meal_member (
    id        BIGINT AUTO_INCREMENT PRIMARY KEY,
    meal_id   BIGINT   NOT NULL,
    user_id   BIGINT   NOT NULL,
    remark    VARCHAR(200),
    join_time DATETIME NOT NULL,
    CONSTRAINT uk_meal_member UNIQUE (meal_id, user_id),
    KEY idx_meal_member_user (user_id)
);

CREATE TABLE IF NOT EXISTS t_meal_order_item (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    meal_id     BIGINT   NOT NULL,
    user_id     BIGINT   NOT NULL,
    recipe_id   BIGINT   NOT NULL,
    quantity    INT      NOT NULL,
    create_time DATETIME NOT NULL,
    update_time DATETIME NOT NULL,
    CONSTRAINT uk_meal_order_item UNIQUE (meal_id, user_id, recipe_id)
);

CREATE TABLE IF NOT EXISTS t_report (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    recipe_id   BIGINT       NOT NULL,
    reporter_id BIGINT       NOT NULL,
    reason      VARCHAR(200) NOT NULL,
    status      TINYINT      NOT NULL DEFAULT 0,
    create_time DATETIME     NOT NULL,
    handle_time DATETIME,
    KEY idx_report_recipe (recipe_id)
);

CREATE TABLE IF NOT EXISTS t_image_check (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT       NOT NULL,
    url           VARCHAR(512) NOT NULL,
    relative_path VARCHAR(128) NOT NULL,
    trace_id      VARCHAR(128),
    status        VARCHAR(16)  NOT NULL,
    label         INT,
    create_time   DATETIME     NOT NULL,
    update_time   DATETIME     NOT NULL,
    KEY idx_image_check_trace (trace_id)
);

CREATE TABLE IF NOT EXISTS t_favorite (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT   NOT NULL,
    recipe_id   BIGINT   NOT NULL,
    create_time DATETIME NOT NULL,
    CONSTRAINT uk_favorite UNIQUE (user_id, recipe_id)
);

CREATE TABLE IF NOT EXISTS t_feedback (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT       NOT NULL,
    content     VARCHAR(500) NOT NULL,
    contact     VARCHAR(50),
    images      VARCHAR(2000),
    status      TINYINT      NOT NULL DEFAULT 0,
    create_time DATETIME     NOT NULL,
    handle_time DATETIME,
    KEY idx_feedback_user (user_id)
);

-- ---------------- 管理后台 ----------------
-- 初始管理员 admin / 123456 和内置角色由管理后台服务首次启动时写入

CREATE TABLE IF NOT EXISTS t_admin_user (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    username         VARCHAR(32)  NOT NULL,
    password_hash    VARCHAR(200) NOT NULL,
    nickname         VARCHAR(32)  NOT NULL,
    status           TINYINT      NOT NULL DEFAULT 1,
    password_changed TINYINT      NOT NULL DEFAULT 0,
    last_login_time  DATETIME,
    create_time      DATETIME     NOT NULL,
    CONSTRAINT uk_admin_user_username UNIQUE (username)
);

CREATE TABLE IF NOT EXISTS t_admin_role (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    code        VARCHAR(32)   NOT NULL,
    name        VARCHAR(32)   NOT NULL,
    remark      VARCHAR(200),
    permissions VARCHAR(1000) NOT NULL,
    builtin     TINYINT       NOT NULL DEFAULT 0,
    create_time DATETIME      NOT NULL,
    CONSTRAINT uk_admin_role_code UNIQUE (code)
);

CREATE TABLE IF NOT EXISTS t_admin_user_role (
    id       BIGINT AUTO_INCREMENT PRIMARY KEY,
    admin_id BIGINT NOT NULL,
    role_id  BIGINT NOT NULL,
    CONSTRAINT uk_admin_user_role UNIQUE (admin_id, role_id)
);

CREATE TABLE IF NOT EXISTS t_admin_log (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    admin_id    BIGINT       NOT NULL,
    admin_name  VARCHAR(32)  NOT NULL,
    action      VARCHAR(64)  NOT NULL,
    detail      VARCHAR(500),
    ip          VARCHAR(64),
    create_time DATETIME     NOT NULL
);
