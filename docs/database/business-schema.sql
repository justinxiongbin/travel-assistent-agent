-- 智能旅游助手业务表结构 | MySQL 5.7.38 / 8.0.16+（CHECK 仅 8.0.16+ 生效） | 仅新增 13 张业务表，不修改已有表和数据。
-- 已有脚手架库：核对目标库和 17 张基线表。已有业务表时只执行核实缺失的 CREATE TABLE，不要整份重放。
-- 若同名表已存在或中途报错，立即停止逐表核对；不要重放本文件或空库入口。
SET NAMES utf8mb4 COLLATE utf8mb4_general_ci;

CREATE TABLE `travel_user` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '游客账号主键 ID',
    `username` VARCHAR(64) NOT NULL COMMENT '游客登录名，游客账号内唯一，与后台账号命名空间分离',
    `password_hash` VARCHAR(255) NOT NULL COMMENT '游客登录密码的单向哈希，不存明文',
    `nickname` VARCHAR(64) NULL DEFAULT NULL COMMENT '注册时必填的昵称，兼容历史空值',
    `avatar` BLOB NULL COMMENT '注册头像：128×128 JPEG 缩略图，历史账号可为空',
    `memory_enabled` TINYINT NOT NULL DEFAULT 0 COMMENT '个性化记忆开关：0-关闭，1-开启，默认关闭',
    `update_actor_type` TINYINT NOT NULL COMMENT '最近修改人类型：1-游客本人，2-后台管理员；决定 update_by 的账号来源',
    `status` TINYINT NOT NULL DEFAULT 0 COMMENT '游客账号开关：0-启用，1-停用，默认启用',
    `is_delete` TINYINT NOT NULL DEFAULT 0 COMMENT '游客账号删除标记：0-未删除，1-已删除',
    `create_by` BIGINT NULL DEFAULT NULL COMMENT '注册游客本人 ID，首写可空，取得自增 ID 后同事务回填',
    `update_by` BIGINT NULL DEFAULT NULL COMMENT '最近修改人 ID，按 update_actor_type 区分游客与管理员，注册同事务回填',
    `create_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '游客账号创建时间',
    `update_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '游客账号最近修改时间',
    PRIMARY KEY (`id`) COMMENT '按 ID 唯一标识游客账号',
    UNIQUE KEY `uk_travel_user_username` (`username`) COMMENT '保证游客登录名在游客表内唯一，逻辑删除后仍占用',
    KEY `idx_user_manage` (`is_delete`, `status`, `create_at`, `id`) COMMENT '后台按账号启停状态及注册时间查询游客' /*!80016 ,
    CONSTRAINT `ck_travel_user_actor` CHECK (`update_actor_type` IN (1, 2) AND `memory_enabled` IN (0, 1)),
    CONSTRAINT `ck_travel_user_status` CHECK (`status` IN (0, 1)),
    CONSTRAINT `ck_travel_user_deleted` CHECK (`is_delete` IN (0, 1)) */
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC COMMENT='Android 游客账号：独立登录身份、启停和长期记忆开关';

CREATE TABLE `travel_preference` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '长期偏好主键 ID',
    `user_id` BIGINT NOT NULL COMMENT '偏好所属游客 ID，关联 travel_user.id',
    `category` VARCHAR(40) NOT NULL COMMENT '偏好分类，如饮食、景点、住宿、节奏',
    `preference_key` VARCHAR(100) NOT NULL COMMENT '语义归类键，用于查找同类偏好并去重或解决冲突',
    `content` VARCHAR(500) NOT NULL COMMENT '游客可查看和修改的长期偏好内容',
    `is_delete` TINYINT NOT NULL DEFAULT 0 COMMENT '长期偏好删除标记：0-未删除，1-已删除',
    `create_by` BIGINT NOT NULL COMMENT '发起创建的游客 ID，关联 travel_user.id',
    `update_by` BIGINT NOT NULL COMMENT '发起最近修改的游客 ID，关联 travel_user.id',
    `create_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '长期偏好创建时间',
    `update_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '长期偏好最近修改时间',
    PRIMARY KEY (`id`) COMMENT '按 ID 唯一标识长期偏好',
    KEY `idx_preference_owner` (`user_id`, `is_delete`, `preference_key`) COMMENT '按游客召回未删除的偏好或查找冲突项' /*!80016 ,
    CONSTRAINT `ck_travel_preference_deleted` CHECK (`is_delete` IN (0, 1)) */
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC COMMENT='游客明确要求长期记住的偏好，不保存临时预算或本次例外';

CREATE TABLE `travel_faq` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '标准问答主键 ID',
    `category` VARCHAR(50) NOT NULL COMMENT '标准问答分类，如预算、行程',
    `question` VARCHAR(500) NOT NULL COMMENT '标准问题原文',
    `answer` TEXT NOT NULL COMMENT '纯标准问题命中后直接返回的答案',
    `index_revision` INT NOT NULL DEFAULT 1 COMMENT '当前问法索引批次号，修改问法或重建时递增',
    `index_state` TINYINT NOT NULL DEFAULT 0 COMMENT '整组问法索引阶段：0-待处理，1-处理中，2-就绪，3-失败',
    `failure_reason` VARCHAR(500) NULL DEFAULT NULL COMMENT '最近一轮问法索引失败的脱敏原因',
    `status` TINYINT NOT NULL DEFAULT 0 COMMENT '标准问答开关：0-启用，1-停用，默认启用',
    `is_delete` TINYINT NOT NULL DEFAULT 0 COMMENT '标准问答删除标记：0-未删除，1-已删除',
    `create_by` BIGINT NOT NULL COMMENT '创建该资料的后台用户 ID，关联 sys_user.id',
    `update_by` BIGINT NOT NULL COMMENT '最近修改该资料的后台用户 ID，关联 sys_user.id',
    `create_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '标准问答创建时间',
    `update_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '标准问答最近修改时间',
    PRIMARY KEY (`id`) COMMENT '按 ID 唯一标识标准问答',
    KEY `idx_faq_manage` (`is_delete`, `category`, `status`, `update_at`, `id`) COMMENT '按分类及启停筛选标准问答并按最近修改排序' /*!80016 ,
    CONSTRAINT `ck_travel_faq_index` CHECK (`index_revision` > 0 AND `index_state` IN (0, 1, 2, 3)),
    CONSTRAINT `ck_travel_faq_status` CHECK (`status` IN (0, 1)),
    CONSTRAINT `ck_travel_faq_deleted` CHECK (`is_delete` IN (0, 1)) */
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC COMMENT='旅游标准问答：标准问题、答案和整组问法的索引状态';

CREATE TABLE `travel_faq_variant` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '相似问法主键 ID',
    `faq_id` BIGINT NOT NULL COMMENT '所属标准问答 ID，关联 travel_faq.id',
    `question` VARCHAR(500) NOT NULL COMMENT '用于语义匹配的相似问法原文',
    `create_by` BIGINT NOT NULL COMMENT '创建该资料的后台用户 ID，关联 sys_user.id',
    `update_by` BIGINT NOT NULL COMMENT '最近修改该资料的后台用户 ID，关联 sys_user.id',
    `create_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '相似问法创建时间',
    `update_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '相似问法最近修改时间',
    PRIMARY KEY (`id`) COMMENT '按 ID 唯一标识相似问法',
    KEY `idx_variant_faq` (`faq_id`, `id`) COMMENT '按标准问答加载相似问法或重建整组索引'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC COMMENT='FAQ 相似问法：每条问法复用所属标准问题的答案';

CREATE TABLE `travel_knowledge_base` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '知识库主键 ID',
    `district_id` BIGINT NOT NULL COMMENT '知识库所属市级行政区划代码，关联 sys_district.id',
    `name` VARCHAR(120) NOT NULL COMMENT '知识库名称，如长沙游玩攻略',
    `status` TINYINT NOT NULL DEFAULT 0 COMMENT '知识库开关：0-启用，1-停用，默认启用',
    `is_delete` TINYINT NOT NULL DEFAULT 0 COMMENT '知识库删除标记：0-未删除，1-已删除',
    `create_by` BIGINT NOT NULL COMMENT '创建该资料的后台用户 ID，关联 sys_user.id',
    `update_by` BIGINT NOT NULL COMMENT '最近修改该资料的后台用户 ID，关联 sys_user.id',
    `create_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '知识库创建时间',
    `update_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '知识库最近修改时间',
    PRIMARY KEY (`id`) COMMENT '按 ID 唯一标识知识库',
    KEY `idx_kb_district` (`district_id`, `is_delete`, `status`) COMMENT '查询当前城市可用的知识库' /*!80016 ,
    CONSTRAINT `ck_travel_knowledge_base_status` CHECK (`status` IN (0, 1)),
    CONSTRAINT `ck_travel_knowledge_base_deleted` CHECK (`is_delete` IN (0, 1)) */
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC COMMENT='旅游知识库：按市级行政区划管理可供检索的攻略集合';

CREATE TABLE `travel_document` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '攻略文档主键 ID',
    `knowledge_base_id` BIGINT NOT NULL COMMENT '所属知识库 ID，关联 travel_knowledge_base.id',
    `file_name` VARCHAR(255) NOT NULL COMMENT '上传时的原始文件名，含扩展名',
    `file_type` VARCHAR(12) NOT NULL COMMENT '解析类型：txt-纯文本，md-Markdown，pdf-文本型 PDF',
    `object_key` VARCHAR(512) NOT NULL COMMENT '原文件的对象存储键，不存带凭据的下载链接',
    `source` VARCHAR(512) NULL DEFAULT NULL COMMENT '可展示的文档出处或原始来源链接',
    `index_revision` INT NOT NULL DEFAULT 1 COMMENT '当前文档处理批次号，每次重试或重建递增',
    `index_state` TINYINT NOT NULL DEFAULT 0 COMMENT '处理阶段：0-待处理，1-解析，2-分块，3-向量化，4-就绪，5-失败',
    `progress_percent` TINYINT NOT NULL DEFAULT 0 COMMENT '当前批次整体处理进度，单位百分比，范围 0 至 100',
    `failure_reason` VARCHAR(500) NULL DEFAULT NULL COMMENT '本批处理失败的脱敏原因，成功后清空',
    `status` TINYINT NOT NULL DEFAULT 0 COMMENT '攻略文档开关：0-启用，1-停用，默认启用',
    `is_delete` TINYINT NOT NULL DEFAULT 0 COMMENT '攻略文档删除标记：0-未删除，1-已删除',
    `create_by` BIGINT NOT NULL COMMENT '创建该资料的后台用户 ID，关联 sys_user.id',
    `update_by` BIGINT NOT NULL COMMENT '最近修改该资料的后台用户 ID，关联 sys_user.id',
    `create_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '攻略文档创建时间',
    `update_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '攻略文档最近修改时间',
    PRIMARY KEY (`id`) COMMENT '按 ID 唯一标识攻略文档',
    KEY `idx_document_list` (`knowledge_base_id`, `is_delete`, `update_at`, `id`) COMMENT '按知识库查看未删除文件及最近更新的进度' /*!80016 ,
    CONSTRAINT `ck_travel_document_index` CHECK (`index_revision` > 0 AND `index_state` IN (0, 1, 2, 3, 4, 5) AND `progress_percent` BETWEEN 0 AND 100),
    CONSTRAINT `ck_travel_document_format` CHECK (`file_type` IN ('txt', 'md', 'pdf')),
    CONSTRAINT `ck_travel_document_status` CHECK (`status` IN (0, 1)),
    CONSTRAINT `ck_travel_document_deleted` CHECK (`is_delete` IN (0, 1)) */
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC COMMENT='攻略文档：原文件来源、处理进度及当前检索批次';

CREATE TABLE `travel_document_chunk` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '攻略检索片段主键 ID',
    `document_id` BIGINT NOT NULL COMMENT '来源文档 ID，关联 travel_document.id',
    `index_revision` INT NOT NULL COMMENT '切分时对应的文档处理批次号',
    `chunk_no` INT NOT NULL COMMENT '片段在该批文档中的顺序，从 1 开始',
    `content` TEXT NOT NULL COMMENT '用于检索和展示引用的片段原文',
    `source_locator` VARCHAR(255) NULL DEFAULT NULL COMMENT '片段出处，如页码、章节或段落范围',
    `create_by` BIGINT NOT NULL COMMENT '创建该资料的后台用户 ID，关联 sys_user.id',
    `update_by` BIGINT NOT NULL COMMENT '最近修改该资料的后台用户 ID，关联 sys_user.id',
    `create_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '攻略检索片段创建时间',
    `update_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '攻略检索片段最近修改时间',
    PRIMARY KEY (`id`) COMMENT '按 ID 唯一标识攻略检索片段',
    KEY `idx_chunk_document` (`document_id`, `index_revision`, `chunk_no`) COMMENT '按文档及批次顺序读取片段，支持清理旧批次' /*!80016 ,
    CONSTRAINT `ck_travel_document_chunk_sequence` CHECK (`index_revision` > 0 AND `chunk_no` > 0) */
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC COMMENT='攻略检索片段：按文档批次保留可引用原文与定位';

CREATE TABLE `travel_trip` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '行程主键 ID',
    `user_id` BIGINT NOT NULL COMMENT '行程所属游客 ID，关联 travel_user.id',
    `name` VARCHAR(120) NOT NULL COMMENT '游客保存或修改的行程名称',
    `destination_name` VARCHAR(100) NOT NULL COMMENT '保存时的目的地名称快照',
    `start_date` DATE NOT NULL COMMENT '行程首日，当地自然日，含当天',
    `end_date` DATE NOT NULL COMMENT '行程末日，当地自然日，含当天',
    `traveler_count` INT NOT NULL COMMENT '实际出行人数，单位人',
    `budget_amount` DECIMAL(12,2) NULL DEFAULT NULL COMMENT '用户给出的预算金额，人民币元，2 位小数；空为未指定',
    `budget_basis` TINYINT NULL DEFAULT NULL COMMENT '原始预算口径：1-全团总额，2-每人；未指定金额则为空',
    `trip_constraints` JSON NULL COMMENT '本次行程已确认的限制与偏好快照，如不爬山、预算范围',
    `weather_snapshot` JSON NULL COMMENT '行程使用的各日天气快照，含预报日期、来源、查询时间和模拟标识',
    `revision` INT NOT NULL DEFAULT 1 COMMENT '保存时的并发校验号，确认修改或改名后递增，不保存历史版本',
    `is_delete` TINYINT NOT NULL DEFAULT 0 COMMENT '行程删除标记：0-未删除，1-已删除',
    `create_by` BIGINT NOT NULL COMMENT '发起创建的游客 ID，关联 travel_user.id',
    `update_by` BIGINT NOT NULL COMMENT '发起最近修改的游客 ID，关联 travel_user.id',
    `create_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '行程创建时间',
    `update_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '行程最近修改时间',
    PRIMARY KEY (`id`) COMMENT '按 ID 唯一标识行程',
    KEY `idx_trip_owner` (`user_id`, `is_delete`, `update_at`, `id`) COMMENT '按游客列出未删除行程，最近修改优先' /*!80016 ,
    CONSTRAINT `ck_travel_trip_schedule` CHECK (`end_date` >= `start_date` AND `traveler_count` > 0 AND `revision` > 0),
    CONSTRAINT `ck_travel_trip_budget` CHECK ((`budget_amount` IS NULL AND `budget_basis` IS NULL) OR (`budget_amount` IS NOT NULL AND `budget_amount` >= 0 AND `budget_basis` IS NOT NULL AND `budget_basis` IN (1, 2))),
    CONSTRAINT `ck_travel_trip_deleted` CHECK (`is_delete` IN (0, 1)) */
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC COMMENT='已保存行程：仅保留游客最近一次确认的行程及预算条件';

CREATE TABLE `travel_trip_activity` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '分时活动主键 ID',
    `trip_id` BIGINT NOT NULL COMMENT '所属行程 ID，关联 travel_trip.id',
    `activity_date` DATE NOT NULL COMMENT '活动所在的行程自然日',
    `time_slot` TINYINT NOT NULL COMMENT '行程时段：1-上午，2-下午，3-晚上',
    `sort_no` INT NOT NULL COMMENT '同一天同一时段内的活动顺序，从 1 开始；局部替换沿用原顺序',
    `start_time` TIME NULL DEFAULT NULL COMMENT '当天建议开始时间，未精确到钟点时为空',
    `end_time` TIME NULL DEFAULT NULL COMMENT '当天建议结束时间，与开始时间同时提供或同时为空',
    `activity_name` VARCHAR(200) NOT NULL COMMENT '确认时的活动、景点或美食名称',
    `reason` VARCHAR(500) NULL DEFAULT NULL COMMENT '当时的推荐理由或活动说明',
    `duration_minutes` INT NULL DEFAULT NULL COMMENT '仅按时段安排时建议停留的分钟数；有起止时间时由时间差计算',
    `arrival_transport` VARCHAR(255) NULL DEFAULT NULL COMMENT '上一活动到本活动的交通方式和建议；费用另列',
    `notes` VARCHAR(500) NULL DEFAULT NULL COMMENT '本次游玩注意事项',
    `place_snapshot` JSON NULL COMMENT '保存时的地址、开放说明、室内外和出处快照，不从现行目录覆盖',
    `create_by` BIGINT NOT NULL COMMENT '发起创建的游客 ID，关联 travel_user.id',
    `update_by` BIGINT NOT NULL COMMENT '发起最近修改的游客 ID，关联 travel_user.id',
    `create_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '分时活动创建时间',
    `update_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '分时活动最近修改时间',
    PRIMARY KEY (`id`) COMMENT '按 ID 唯一标识分时活动',
    KEY `idx_activity_schedule` (`trip_id`, `activity_date`, `time_slot`, `sort_no`, `id`) COMMENT '按行程、日期和时段定位活动，按时段内顺序展示' /*!80016 ,
    CONSTRAINT `ck_travel_trip_activity_slot` CHECK (`time_slot` IN (1, 2, 3) AND `sort_no` > 0),
    CONSTRAINT `ck_travel_trip_activity_schedule` CHECK ((`start_time` IS NULL AND `end_time` IS NULL AND (`duration_minutes` IS NULL OR `duration_minutes` > 0))
        OR (`start_time` IS NOT NULL AND `end_time` IS NOT NULL AND `start_time` >= '00:00:00' AND `end_time` < '24:00:00' AND `end_time` > `start_time` AND `duration_minutes` IS NULL)) */
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC COMMENT='已确认行程的分时活动：保存地点、安排和到达方式快照';

CREATE TABLE `travel_trip_cost` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '费用明细主键 ID',
    `trip_id` BIGINT NOT NULL COMMENT '所属行程 ID，关联 travel_trip.id',
    `activity_id` BIGINT NULL DEFAULT NULL COMMENT '对应同一行程的活动 ID，关联 travel_trip_activity.id；全程费用为空',
    `category` TINYINT NOT NULL COMMENT '费用类别：1-交通，2-住宿，3-餐饮，4-门票，5-其他',
    `item_name` VARCHAR(160) NOT NULL COMMENT '费用项目快照，如户外花展门票或往返大交通',
    `cost_basis` TINYINT NOT NULL COMMENT '费用口径：1-已知，2-估算，3-待核价，4-用户明确排除；仅前两项计入',
    `unit_price` DECIMAL(12,2) NULL DEFAULT NULL COMMENT '确认时的单价，人民币元，2 位小数；0 为免费，待核价或排除时为空',
    `billing_unit` TINYINT NULL DEFAULT NULL COMMENT '计价单位：1-全团一笔，2-每人，3-每间夜，4-每人天，5-每晚；未计入时可空',
    `quantity` INT NULL DEFAULT NULL COMMENT '计价数量：人数或房间数；全团一笔和每晚按 1 计，未计入时可空',
    `period_count` INT NULL DEFAULT NULL COMMENT '每间夜或每晚的晚数、每人天的天数；其他单位为空',
    `basis_note` VARCHAR(500) NULL DEFAULT NULL COMMENT '价格依据、估算说明、缺价或排除原因',
    `create_by` BIGINT NOT NULL COMMENT '发起创建的游客 ID，关联 travel_user.id',
    `update_by` BIGINT NOT NULL COMMENT '发起最近修改的游客 ID，关联 travel_user.id',
    `create_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '费用明细创建时间',
    `update_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '费用明细最近修改时间',
    PRIMARY KEY (`id`) COMMENT '按 ID 唯一标识费用明细',
    KEY `idx_cost_trip` (`trip_id`, `activity_id`, `id`) COMMENT '按行程读取整张账单或定位指定活动的关联费用' /*!80016 ,
    CONSTRAINT `ck_travel_trip_cost_category` CHECK (`category` IN (1, 2, 3, 4, 5)),
    CONSTRAINT `ck_travel_trip_cost_pricing` CHECK ((`cost_basis` IN (1, 2) AND `unit_price` IS NOT NULL AND `unit_price` >= 0 AND `billing_unit` IS NOT NULL AND `quantity` IS NOT NULL)
        OR (`cost_basis` IN (3, 4) AND `unit_price` IS NULL)),
    CONSTRAINT `ck_travel_trip_cost_quantity` CHECK ((`quantity` IS NULL OR `quantity` > 0) AND (`period_count` IS NULL OR `period_count` > 0)
        AND (`billing_unit` IS NULL OR `billing_unit` IN (1, 2, 3, 4, 5))
        AND (`billing_unit` NOT IN (1, 5) OR `quantity` = 1)),
    CONSTRAINT `ck_travel_trip_cost_period` CHECK ((`period_count` IS NULL AND (`cost_basis` IN (3, 4) OR `billing_unit` IN (1, 2)))
        OR (`period_count` IS NOT NULL AND `billing_unit` IS NOT NULL AND `billing_unit` IN (3, 4, 5))) */
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC COMMENT='已确认行程的费用明细：按计价因子复算，不存汇总金额';

CREATE TABLE `travel_conversation` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '游客会话主键 ID',
    `user_id` BIGINT NOT NULL COMMENT '会话所属游客 ID，关联 travel_user.id',
    `title` VARCHAR(120) NOT NULL COMMENT '历史会话列表标题',
    `current_trip_id` BIGINT NULL DEFAULT NULL COMMENT '本会话选中的本人行程 ID，关联 travel_trip.id；新会话为空',
    `context_json` JSON NULL COMMENT '尚未保存的出行条件、临时偏好与待补项；不存已保存行程副本',
    `is_delete` TINYINT NOT NULL DEFAULT 0 COMMENT '游客会话删除标记：0-未删除，1-已删除',
    `create_by` BIGINT NOT NULL COMMENT '发起创建的游客 ID，关联 travel_user.id',
    `update_by` BIGINT NOT NULL COMMENT '发起最近修改的游客 ID，关联 travel_user.id',
    `create_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '游客会话创建时间',
    `update_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '游客会话最近修改时间',
    PRIMARY KEY (`id`) COMMENT '按 ID 唯一标识游客会话',
    KEY `idx_conversation_owner` (`user_id`, `is_delete`, `update_at`, `id`) COMMENT '按游客查询最近活跃的未删除会话',
    KEY `idx_conversation_trip` (`current_trip_id`, `user_id`) COMMENT '行程删除时定位需解除当前选择的本人会话' /*!80016 ,
    CONSTRAINT `ck_travel_conversation_deleted` CHECK (`is_delete` IN (0, 1)) */
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC COMMENT='游客会话：当前选中的行程和仅本会话有效的出行条件';

CREATE TABLE `travel_message` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '会话消息主键 ID',
    `conversation_id` BIGINT NOT NULL COMMENT '消息所属会话 ID，关联 travel_conversation.id',
    `speaker` TINYINT NOT NULL COMMENT '消息发送方：1-游客，2-助手',
    `reply_to_id` BIGINT NULL DEFAULT NULL COMMENT '本轮对应的游客问题 ID，关联同会话 travel_message.id；游客消息为空',
    `content` MEDIUMTEXT NULL COMMENT '可展示的正文或已收到的部分回答，流式等待时可空',
    `message_state` TINYINT NOT NULL COMMENT '消息阶段：0-生成中，1-完成，2-已停止，3-失败；游客消息直接为完成',
    `faq_result` TINYINT NULL DEFAULT NULL COMMENT '游客问题的 FAQ 匹配结果：0-未命中，1-命中；未走匹配时为空',
    `result_json` JSON NULL COMMENT '可见引用、天气和工具结果摘要或卡片信息，不含模型私有推理',
    `trip_id` BIGINT NULL DEFAULT NULL COMMENT '当前操作对应的本人行程 ID，关联 travel_trip.id；首次保存前可空',
    `base_revision` INT NULL DEFAULT NULL COMMENT '改程预览所针对的行程校验号，首次保存和普通消息为空',
    `proposal_state` TINYINT NULL DEFAULT NULL COMMENT '行程提案：0-待确认，1-已保存，2-已取消，3-已失效；非提案为空',
    `proposal_json` JSON NULL COMMENT '仅待确认期间保存的结构化初稿或局部修改与费用差异，提案结束清空',
    `create_by` BIGINT NOT NULL COMMENT '发起创建的游客 ID，关联 travel_user.id',
    `update_by` BIGINT NOT NULL COMMENT '发起最近修改的游客 ID，关联 travel_user.id',
    `create_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '会话消息创建时间',
    `update_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '会话消息最近修改时间',
    PRIMARY KEY (`id`) COMMENT '按 ID 唯一标识会话消息',
    KEY `idx_message_history` (`conversation_id`, `id`) COMMENT '按会话顺序加载历史消息或倒取最近若干轮',
    KEY `idx_message_faq` (`faq_result`, `create_at`, `id`) COMMENT '按时间查找未命中 FAQ 的问题',
    KEY `idx_message_proposal` (`conversation_id`, `proposal_state`, `id`) COMMENT '查找会话当前待确认的提案或使过期提案失效' /*!80016 ,
    CONSTRAINT `ck_travel_message_state` CHECK (`speaker` IN (1, 2) AND `message_state` IN (0, 1, 2, 3) AND (`faq_result` IS NULL OR `faq_result` IN (0, 1))),
    CONSTRAINT `ck_travel_message_proposal` CHECK ((`proposal_state` IS NULL AND `proposal_json` IS NULL)
        OR (`proposal_state` IS NOT NULL AND `speaker` = 2 AND `message_state` = 1
            AND ((`proposal_state` = 0 AND `proposal_json` IS NOT NULL) OR (`proposal_state` IN (1, 2, 3) AND `proposal_json` IS NULL)))),
    CONSTRAINT `ck_travel_message_reply` CHECK ((`speaker` = 1 AND `reply_to_id` IS NULL AND `message_state` = 1) OR (`speaker` = 2 AND `reply_to_id` IS NOT NULL AND `faq_result` IS NULL)),
    CONSTRAINT `ck_travel_message_target` CHECK ((`base_revision` IS NULL OR (`trip_id` IS NOT NULL AND `base_revision` > 0))
        AND (`proposal_state` <> 0 OR `trip_id` IS NULL OR `base_revision` IS NOT NULL)
        AND (`proposal_state` <> 1 OR `trip_id` IS NOT NULL)) */
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC COMMENT='会话消息：问答、工具与引用摘要、可确认的行程预览';

CREATE TABLE `travel_sensitive_word` (
    `id` BIGINT NOT NULL AUTO_INCREMENT COMMENT '敏感词主键 ID',
    `word` VARCHAR(100) NOT NULL COMMENT '去除首尾空白的敏感词，保留录入时的大小写',
    `remark` VARCHAR(255) NULL DEFAULT NULL COMMENT '管理员对词条用途或维护原因的说明',
    `status` TINYINT NOT NULL DEFAULT 0 COMMENT '词条开关：0-启用，1-停用；停用仍占用词条',
    `is_delete` TINYINT NOT NULL DEFAULT 0 COMMENT '词条删除标记：0-未删除，1-已删除',
    `create_by` BIGINT NOT NULL COMMENT '创建词条的后台用户 ID，关联 sys_user.id',
    `update_by` BIGINT NOT NULL COMMENT '最近修改词条的后台用户 ID，关联 sys_user.id',
    `create_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '词条创建时间',
    `update_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '词条最近修改时间',
    `word_key` VARCHAR(100) COLLATE utf8mb4_bin GENERATED ALWAYS AS
        (CASE WHEN `is_delete` = 0 THEN LOWER(TRIM(`word`)) ELSE NULL END) VIRTUAL COMMENT '数据库判重键：未删除时转小写，已删除时为空以允许重新添加',
    PRIMARY KEY (`id`) COMMENT '按 ID 唯一标识敏感词记录',
    UNIQUE KEY `uk_sensitive_word_key` (`word_key`) COMMENT '全局未删除的敏感词去重，不区分英文大小写',
    KEY `idx_sensitive_word_status` (`is_delete`, `status`, `id`) COMMENT '按删除标记和启停状态分页查询词条' /*!80016 ,
    CONSTRAINT `ck_sensitive_word_text` CHECK (CHAR_LENGTH(TRIM(`word`)) > 0),
    CONSTRAINT `ck_sensitive_word_status` CHECK (`status` IN (0, 1)),
    CONSTRAINT `ck_sensitive_word_deleted` CHECK (`is_delete` IN (0, 1)) */
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci ROW_FORMAT=DYNAMIC COMMENT='后台维护的全局敏感词库，词条按启停和删除状态管理';
