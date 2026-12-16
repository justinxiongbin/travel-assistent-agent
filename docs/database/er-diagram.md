# 智能旅游助手 · 首版 ER 图

14 张业务表，按三条业务线阅读。图中重复出现的表是同一张表；`sys_user`、`sys_district` 是原表。虚线是服务端维护的逻辑关联，不创建数据库外键。`||` 表示恰好一个，`|o` 表示零或一个，`o{` 表示零到多个。字段类型、约束与注释见[业务表结构](business-schema.sql)和[游客增量](android-api.sql)。

## 1. 游客、会话与偏好

```mermaid
erDiagram
    travel_user ||..o{ travel_user_session : "user_id 可撤销登录令牌"
    travel_user ||..o{ travel_preference : "user_id 长期偏好"
    travel_user ||..o{ travel_conversation : "user_id 会话归属"
    travel_user ||..o{ travel_trip : "user_id 行程归属"
    travel_conversation ||..o{ travel_message : "conversation_id 历史消息"
    travel_message |o..o{ travel_message : "reply_to_id 同一问题可重新生成"
    travel_trip |o..o{ travel_conversation : "current_trip_id 当前选中"
    travel_trip |o..o{ travel_message : "trip_id 操作目标"
    sys_user |o..o{ travel_user : "update_by 仅后台修改时"
    travel_user_session {
        CHAR token_hash PK
        BIGINT user_id
        BIGINT session_epoch
        DATETIME expires_at
    }
    travel_user {
        BIGINT session_epoch
        BIGINT workspace_version
        CHAR active_chat
        BIGINT id PK
        VARCHAR username UK
        VARCHAR password_hash
        VARCHAR nickname
        BLOB avatar
        TINYINT memory_enabled
        TINYINT update_actor_type
    }
    travel_conversation {
        CHAR public_id
        BIGINT id PK
        BIGINT user_id
        BIGINT current_trip_id
        JSON context_json
    }
    travel_message {
        BIGINT id PK
        BIGINT conversation_id
        BIGINT reply_to_id
        BIGINT trip_id
        JSON result_json
        INT base_revision
        TINYINT proposal_state
        JSON proposal_json
    }
```

游客与管理员是两套账号。`travel_user.update_actor_type=2` 时才按 `sys_user.id` 解释 `update_by`，不是两端账号绑定。会话选中的行程和消息指向的行程都必须属于该会话的游客；回复只能指向同会话的游客问题。Android 用户必须先登录，`travel_user_session` 保存令牌摘要，登录令牌签发后 30 天有效。服务端拒绝旧匿名凭证，历史匿名账号和关联数据不删除、不迁移。SSE 尚未提交的预览暂存 API 进程 5 分钟，并非一条消息。提交后，问答展示快照在 `result_json`，改程建议另有 30 分钟确认期限；旧会话、旧行程版本或过期提案不得确认。

## 2. 保存的行程与账单

```mermaid
erDiagram
    travel_user ||..o{ travel_trip : "user_id 本人的行程"
    travel_trip ||..o{ travel_trip_activity : "trip_id 分时安排"
    travel_trip ||..o{ travel_trip_cost : "trip_id 整张账单"
    travel_trip_activity |o..o{ travel_trip_cost : "activity_id 可选活动"
    travel_trip {
        CHAR public_id
        INT day_count
        BIGINT id PK
        BIGINT user_id
        VARCHAR destination_name
        DATE start_date
        DATE end_date
        DECIMAL budget_amount
        TINYINT budget_basis
        JSON trip_constraints
        INT revision
    }
    travel_trip_activity {
        INT day_no
        BIGINT id PK
        BIGINT trip_id
        VARCHAR activity_name
        DATE activity_date
        TINYINT time_slot
        INT sort_no
        TIME start_time
        TIME end_time
        VARCHAR reason
        VARCHAR notes
    }
    travel_trip_cost {
        BIGINT id PK
        BIGINT trip_id
        BIGINT activity_id
        TINYINT category
        TINYINT cost_basis
        DECIMAL unit_price
        TINYINT billing_unit
        INT quantity
        INT period_count
    }
```

`trip_constraints` 保留完整确认快照：`visits` 为高德地点和同日相邻路段，`expenses` 为实际计价明细。每站投影为一条活动，每项费用投影为一条费用记录。`activity_id` 是可选关联；若使用，两个 `trip_id` 必须一致。已知和估算项按单价 × 数量 × 期数汇总，未知价为 `NULL`，不当成免费。

局部改程由当前行程版本生成预览，确认后在一个事务内同步主表快照、活动和账单；取消不动原行程。`revision` 防止旧版覆盖，不是历史版本表。高德地点、路线与和风天气数据不是本地目录，行程无需关联运营资料或预先录入目的地。

## 3. 后台维护与检索

```mermaid
erDiagram
    sys_district ||..o{ travel_knowledge_base : "district_id 市级区划"
    travel_knowledge_base ||..o{ travel_document : "knowledge_base_id 原文档"
    travel_document ||..o{ travel_document_chunk : "document_id 引用片段"
    travel_faq ||..o{ travel_faq_variant : "faq_id 相似问法"
    sys_user ||..o{ travel_sensitive_word : "create_by 创建词条"
    sys_user ||..o{ travel_sensitive_word : "update_by 修改词条"
    travel_sensitive_word {
        BIGINT id PK
        VARCHAR word
        VARCHAR word_key UK
        TINYINT status
        TINYINT is_delete
    }
    travel_faq {
        BIGINT id PK
        VARCHAR question
        INT index_revision
        TINYINT index_state
    }
    travel_knowledge_base {
        BIGINT id PK
        BIGINT district_id
        VARCHAR name
        TINYINT status
    }
    travel_document {
        BIGINT id PK
        BIGINT knowledge_base_id
        INT index_revision
        TINYINT index_state
    }
    travel_document_chunk {
        BIGINT id PK
        BIGINT document_id
        INT index_revision
        INT chunk_no
    }
```

标准问答全局共用。新回答采用的攻略片段须匹配目标市级区划、启用中的知识库、就绪文档及相同 `index_revision`。`sys_district` 管理的是攻略覆盖范围，不限制可规划的城市。回答引用与天气来源是当时的快照，不能代替新的实时查询。

为避免重复连线，审计字段统一按[设计说明](database-design.md)解释：资料的操作人指向 `sys_user.id`，个人数据的操作人指向 `travel_user.id`；所有权另由所属游客或父记录确定。
