-- ZjGuide 表结构：MySQL 8.0
-- 迁移编号规则：各模块先在本群认领编号，已合并执行的迁移不得改写。

CREATE TABLE app_user (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    username      VARCHAR(20)  NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    nickname      VARCHAR(50)  NULL,
    role          VARCHAR(20)  NOT NULL DEFAULT 'USER',
    status        TINYINT      NOT NULL DEFAULT 1,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_app_user_username (username)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE hardware (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    category    VARCHAR(20)   NOT NULL,
    brand       VARCHAR(50)   NOT NULL,
    model       VARCHAR(120)  NOT NULL,
    params      JSON          NULL,
    compat_tags JSON          NULL,
    perf_score  INT           NULL,
    ref_price   DECIMAL(10,2) NULL,
    status      TINYINT       NOT NULL DEFAULT 1,
    created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_hardware_brand_model (brand, model),
    KEY idx_hardware_category (category, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE hardware_alias (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    hardware_id BIGINT       NOT NULL,
    alias       VARCHAR(120) NOT NULL,
    alias_norm  VARCHAR(120) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_alias_norm (alias_norm),
    KEY idx_alias_hardware (hardware_id),
    CONSTRAINT fk_alias_hardware FOREIGN KEY (hardware_id) REFERENCES hardware (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE price (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    hardware_id BIGINT        NOT NULL,
    platform    VARCHAR(20)   NOT NULL,
    price       DECIMAL(10,2) NOT NULL,
    shop        VARCHAR(120)  NULL,
    url         VARCHAR(500)  NULL,
    fetched_at  DATETIME      NOT NULL,
    expires_at  DATETIME      NOT NULL,
    PRIMARY KEY (id),
    KEY idx_price_hardware (hardware_id, platform),
    CONSTRAINT fk_price_hardware FOREIGN KEY (hardware_id) REFERENCES hardware (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE build (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    user_id     BIGINT        NULL,
    title       VARCHAR(120)  NOT NULL,
    source      VARCHAR(20)   NOT NULL DEFAULT 'MANUAL',
    total_price DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    status      TINYINT       NOT NULL DEFAULT 0,
    share_code  VARCHAR(32)   NOT NULL,
    created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_build_share_code (share_code),
    KEY idx_build_user (user_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE build_item (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    build_id    BIGINT        NOT NULL,
    hardware_id BIGINT        NOT NULL,
    category    VARCHAR(20)   NOT NULL,
    qty         INT           NOT NULL DEFAULT 1,
    unit_price  DECIMAL(10,2) NOT NULL,
    platform    VARCHAR(20)   NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_build_item_slot (build_id, category),
    KEY idx_build_item_hardware (hardware_id),
    CONSTRAINT fk_item_build FOREIGN KEY (build_id) REFERENCES build (id),
    CONSTRAINT fk_item_hardware FOREIGN KEY (hardware_id) REFERENCES hardware (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE favorite (
    id         BIGINT   NOT NULL AUTO_INCREMENT,
    user_id    BIGINT   NOT NULL,
    build_id   BIGINT   NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_favorite_user_build (user_id, build_id),
    CONSTRAINT fk_favorite_build FOREIGN KEY (build_id) REFERENCES build (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE compat_rule (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    code             VARCHAR(20)  NOT NULL,
    level            VARCHAR(10)  NOT NULL,
    cond             JSON         NULL,
    message_template VARCHAR(500) NULL,
    enabled          TINYINT      NOT NULL DEFAULT 1,
    PRIMARY KEY (id),
    UNIQUE KEY uk_compat_rule_code (code)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE ai_config (
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    provider_name   VARCHAR(50)   NOT NULL,
    base_url        VARCHAR(300)  NOT NULL,
    model           VARCHAR(100)  NOT NULL,
    api_key_cipher  VARCHAR(1000) NULL,
    temperature     DECIMAL(3,2)  NOT NULL DEFAULT 0.30,
    timeout_seconds INT           NOT NULL DEFAULT 20,
    is_default      TINYINT       NOT NULL DEFAULT 0,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE ai_prompt (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    code       VARCHAR(30) NOT NULL,
    version    INT         NOT NULL,
    content    TEXT        NOT NULL,
    enabled    TINYINT     NOT NULL DEFAULT 1,
    created_at DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_ai_prompt_code_version (code, version)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE ai_call_log (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    user_id       BIGINT       NOT NULL,
    request_text  VARCHAR(500) NOT NULL,
    parsed_json   JSON         NULL,
    model         VARCHAR(100) NULL,
    tokens        INT          NULL,
    latency_ms    INT          NULL,
    status        VARCHAR(20)  NOT NULL,
    error_message VARCHAR(500) NULL,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_ai_log_user_time (user_id, created_at),
    KEY idx_ai_log_status (status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
