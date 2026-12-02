-- H2 版本的表结构，供 dev profile 免装数据库启动。
-- 结构必须与 db/migration/V1__schema.sql 保持一致；改 MySQL 结构时同步本文件。
-- 差异仅限 H2 不支持的写法：JSON 用 CLOB，去掉了 ENGINE/CHARSET 与 ON UPDATE 子句。

CREATE TABLE app_user (
    id            BIGINT       AUTO_INCREMENT PRIMARY KEY,
    username      VARCHAR(20)  NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    nickname      VARCHAR(50)  NULL,
    role          VARCHAR(20)  NOT NULL DEFAULT 'USER',
    status        TINYINT      NOT NULL DEFAULT 1,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE hardware (
    id          BIGINT        AUTO_INCREMENT PRIMARY KEY,
    category    VARCHAR(20)   NOT NULL,
    brand       VARCHAR(50)   NOT NULL,
    model       VARCHAR(120)  NOT NULL,
    params      CLOB          NULL,
    compat_tags CLOB          NULL,
    perf_score  INT           NULL,
    ref_price   DECIMAL(10,2) NULL,
    status      TINYINT       NOT NULL DEFAULT 1,
    created_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_hardware_brand_model UNIQUE (brand, model)
);

CREATE TABLE hardware_alias (
    id          BIGINT       AUTO_INCREMENT PRIMARY KEY,
    hardware_id BIGINT       NOT NULL,
    alias       VARCHAR(120) NOT NULL,
    alias_norm  VARCHAR(120) NOT NULL UNIQUE,
    CONSTRAINT fk_alias_hardware FOREIGN KEY (hardware_id) REFERENCES hardware (id)
);

CREATE TABLE price (
    id          BIGINT        AUTO_INCREMENT PRIMARY KEY,
    hardware_id BIGINT        NOT NULL,
    platform    VARCHAR(20)   NOT NULL,
    price       DECIMAL(10,2) NOT NULL,
    shop        VARCHAR(120)  NULL,
    url         VARCHAR(500)  NULL,
    fetched_at  TIMESTAMP     NOT NULL,
    expires_at  TIMESTAMP     NOT NULL,
    CONSTRAINT fk_price_hardware FOREIGN KEY (hardware_id) REFERENCES hardware (id)
);

CREATE TABLE build (
    id          BIGINT        AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT        NULL,
    title       VARCHAR(120)  NOT NULL,
    source      VARCHAR(20)   NOT NULL DEFAULT 'MANUAL',
    total_price DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    status      TINYINT       NOT NULL DEFAULT 0,
    share_code  VARCHAR(32)   NOT NULL UNIQUE,
    created_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE build_item (
    id          BIGINT        AUTO_INCREMENT PRIMARY KEY,
    build_id    BIGINT        NOT NULL,
    hardware_id BIGINT        NOT NULL,
    category    VARCHAR(20)   NOT NULL,
    qty         INT           NOT NULL DEFAULT 1,
    unit_price  DECIMAL(10,2) NOT NULL,
    platform    VARCHAR(20)   NULL,
    CONSTRAINT uk_build_item_slot UNIQUE (build_id, category),
    CONSTRAINT fk_item_build FOREIGN KEY (build_id) REFERENCES build (id),
    CONSTRAINT fk_item_hardware FOREIGN KEY (hardware_id) REFERENCES hardware (id)
);

CREATE TABLE favorite (
    id         BIGINT    AUTO_INCREMENT PRIMARY KEY,
    user_id    BIGINT    NOT NULL,
    build_id   BIGINT    NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_favorite_user_build UNIQUE (user_id, build_id),
    CONSTRAINT fk_favorite_build FOREIGN KEY (build_id) REFERENCES build (id)
);

CREATE TABLE compat_rule (
    id               BIGINT       AUTO_INCREMENT PRIMARY KEY,
    code             VARCHAR(20)  NOT NULL UNIQUE,
    level            VARCHAR(10)  NOT NULL,
    cond             CLOB         NULL,
    message_template VARCHAR(500) NULL,
    enabled          TINYINT      NOT NULL DEFAULT 1
);

CREATE TABLE ai_config (
    id              BIGINT       AUTO_INCREMENT PRIMARY KEY,
    provider_name   VARCHAR(50)  NOT NULL,
    base_url        VARCHAR(300) NOT NULL,
    model           VARCHAR(100) NOT NULL,
    api_key_cipher  VARCHAR(1000) NULL,
    temperature     DECIMAL(3,2) NOT NULL DEFAULT 0.30,
    timeout_seconds INT          NOT NULL DEFAULT 20,
    is_default      TINYINT      NOT NULL DEFAULT 0
);

CREATE TABLE ai_prompt (
    id         BIGINT      AUTO_INCREMENT PRIMARY KEY,
    code       VARCHAR(30) NOT NULL,
    version    INT         NOT NULL,
    content    CLOB        NOT NULL,
    enabled    TINYINT     NOT NULL DEFAULT 1,
    created_at TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_ai_prompt_code_version UNIQUE (code, version)
);

CREATE TABLE ai_call_log (
    id            BIGINT       AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT       NOT NULL,
    request_text  VARCHAR(500) NOT NULL,
    parsed_json   CLOB         NULL,
    model         VARCHAR(100) NULL,
    tokens        INT          NULL,
    latency_ms    INT          NULL,
    status        VARCHAR(20)  NOT NULL,
    error_message VARCHAR(500) NULL,
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
