-- Android 游客 API 增量。前置：business-schema.sql 已完成，MySQL 5.7/8。
-- 仅执行一次。已有数据时先备份并在副本验证；DDL 隐式提交，失败后核对已完成的语句。
SET NAMES utf8mb4;
ALTER TABLE travel_user
    ADD COLUMN session_epoch BIGINT NOT NULL DEFAULT 0 COMMENT '停用时递增，旧令牌永久失效',
    ADD COLUMN workspace_version BIGINT NOT NULL DEFAULT 0 COMMENT '该游客完整工作区的乐观锁版本',
    ADD COLUMN active_chat CHAR(36) NULL COMMENT '当前会话公开标识，冷启动清空';

CREATE TABLE travel_user_session (
    token_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '随机访问令牌的 SHA-256',
    user_id BIGINT NOT NULL COMMENT '所属游客',
    session_epoch BIGINT NOT NULL COMMENT '签发时的账号版本',
    expires_at DATETIME NOT NULL COMMENT '过期时间，按数据库时钟',
    create_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (token_hash),
    KEY idx_session_user (user_id,expires_at),
    KEY idx_session_expiry (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='独立于后台登录的游客会话';

ALTER TABLE travel_trip
    ADD COLUMN public_id CHAR(36) NULL COMMENT '账号内的行程公开标识',
    ADD UNIQUE KEY uk_trip_public (user_id,public_id),
    ADD COLUMN day_count INT NULL COMMENT '游玩天数，日期待定也必须提供。存量记录可从起止日计算',
    MODIFY COLUMN start_date DATE NULL COMMENT '出发日，待定时首尾同时为空',
    MODIFY COLUMN end_date DATE NULL COMMENT '返程日，含当天';

ALTER TABLE travel_trip_activity
    ADD COLUMN day_no INT NULL COMMENT '从 1 开始的行程日序，日期待定时使用',
    MODIFY COLUMN activity_date DATE NULL COMMENT '活动当地日期，待定时为空';

ALTER TABLE travel_conversation
    ADD COLUMN public_id CHAR(36) NULL COMMENT '账号内的会话公开标识',
    ADD UNIQUE KEY uk_conversation_public (user_id,public_id);
