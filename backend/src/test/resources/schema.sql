-- 测试环境最小表结构
CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(100) NOT NULL UNIQUE,
    password VARCHAR(255) NOT NULL,
    nickname VARCHAR(100),
    avatar VARCHAR(255),
    role VARCHAR(20) NOT NULL DEFAULT 'user',
    phone VARCHAR(20),
    email VARCHAR(100),
    phone_verified INT NOT NULL DEFAULT 0,
    email_verified INT NOT NULL DEFAULT 0,
    preference TEXT,
    status INT NOT NULL DEFAULT 1,
    last_login TIMESTAMP,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS sys_login_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    ip VARCHAR(64),
    user_agent VARCHAR(500),
    location VARCHAR(100),
    status INT NOT NULL DEFAULT 1,
    login_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS sys_ai_config (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    config_key VARCHAR(64) NOT NULL UNIQUE,
    config_value VARCHAR(512) NOT NULL,
    value_type VARCHAR(16) NOT NULL DEFAULT 'string',
    group_name VARCHAR(32) NOT NULL,
    label VARCHAR(64) NOT NULL,
    description VARCHAR(256),
    default_value VARCHAR(512) NOT NULL,
    min_value VARCHAR(64),
    max_value VARCHAR(64),
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);

-- qa_conversation / qa_message：RagPipeline 在测试中会双写消息，需要真实表结构支撑
CREATE TABLE IF NOT EXISTS qa_conversation (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    kb_ids CLOB,
    message_count INT NOT NULL DEFAULT 0,
    last_active TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS qa_message (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    role VARCHAR(20) NOT NULL,
    content CLOB NOT NULL,
    sources CLOB,
    provenance CLOB,
    agent_trace CLOB,
    mcp_calls CLOB,
    reflection_log CLOB,
    is_fallback INT NOT NULL DEFAULT 0,
    feedback INT NOT NULL DEFAULT 0,
    tokens_used INT,
    response_time INT,
    ab_experiments CLOB,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- craft：任务工坊记录表（TraceController 集成测试依赖）
CREATE TABLE IF NOT EXISTS craft (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    craft_id VARCHAR(64) NOT NULL UNIQUE,
    user_id BIGINT NOT NULL,
    goal CLOB NOT NULL,
    task_type VARCHAR(50) DEFAULT 'GENERIC',
    execution_mode VARCHAR(20) NOT NULL DEFAULT 'SIMPLE',
    status VARCHAR(20) NOT NULL DEFAULT 'PLANNED',
    output CLOB,
    trace CLOB,
    agents CLOB,
    tools CLOB,
    token_used INT DEFAULT 0,
    elapsed_ms INT DEFAULT 0,
    quality_score DECIMAL(3,2),
    user_rating INT,
    kb_ids CLOB,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    complete_time TIMESTAMP
);

-- 知识库文档表（StatsService 真实聚合依赖）
CREATE TABLE IF NOT EXISTS kb_knowledge_base (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    category VARCHAR(50),
    description CLOB,
    file_url VARCHAR(500),
    file_type VARCHAR(10),
    file_size BIGINT,
    chunk_count INT NOT NULL DEFAULT 0,
    current_version_id BIGINT,
    latest_version_no INT NOT NULL DEFAULT 1,
    file_hash VARCHAR(64),
    status VARCHAR(20) NOT NULL DEFAULT 'uploading',
    error_msg CLOB,
    user_id BIGINT NOT NULL,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS kb_chunk (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    kb_id BIGINT NOT NULL,
    version_id BIGINT,
    content CLOB NOT NULL,
    chunk_index INT,
    metadata CLOB,
    vector_id VARCHAR(100),
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS kb_document_version (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    kb_id BIGINT NOT NULL,
    version_no INT NOT NULL,
    version_label VARCHAR(50),
    file_url VARCHAR(500),
    file_size BIGINT,
    file_hash VARCHAR(64),
    chunk_count INT NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'draft',
    change_summary CLOB,
    effective_time TIMESTAMP,
    expire_time TIMESTAMP,
    created_by BIGINT NOT NULL,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- MCP 工具注册表（StatsService 真实聚合依赖）
CREATE TABLE IF NOT EXISTS mcp_tool_registry (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    description CLOB,
    mode VARCHAR(20) NOT NULL DEFAULT 'embedded',
    call_count BIGINT NOT NULL DEFAULT 0,
    avg_latency_ms INT NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'active',
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- TechBlogHub 测试表（H2 兼容语法，避免 MySQL 专用全文索引）
CREATE TABLE IF NOT EXISTS tech_blog_source (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(50) NOT NULL UNIQUE,
    display_name VARCHAR(100) NOT NULL,
    domain VARCHAR(200) NOT NULL UNIQUE,
    rss_url VARCHAR(500),
    sitemap_url VARCHAR(500),
    api_endpoint VARCHAR(500),
    crawl_strategy VARCHAR(20) NOT NULL DEFAULT 'rss',
    content_selector VARCHAR(200),
    request_interval_ms INT NOT NULL DEFAULT 3000,
    is_active INT NOT NULL DEFAULT 1,
    last_crawled_at TIMESTAMP,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS tech_blog_article (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    source_id BIGINT NOT NULL,
    original_url VARCHAR(500) NOT NULL UNIQUE,
    title_en VARCHAR(500),
    title_zh VARCHAR(500),
    author VARCHAR(200),
    publish_date DATE,
    content_en CLOB,
    content_zh CLOB,
    summary_zh CLOB,
    reading_time_minutes INT,
    tags CLOB,
    status VARCHAR(20) NOT NULL DEFAULT 'pending',
    vector_id VARCHAR(100),
    crawl_task_id VARCHAR(100),
    fail_reason CLOB,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS tech_blog_reading_progress (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    article_id BIGINT NOT NULL,
    is_read INT NOT NULL DEFAULT 0,
    read_progress_percent INT NOT NULL DEFAULT 0,
    last_read_position VARCHAR(50),
    last_read_at TIMESTAMP,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (user_id, article_id)
);

CREATE TABLE IF NOT EXISTS tech_blog_site_export (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    export_name VARCHAR(200) NOT NULL,
    export_path VARCHAR(500),
    article_count INT NOT NULL DEFAULT 0,
    filters CLOB,
    file_size_bytes BIGINT,
    download_count INT NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'processing',
    fail_reason CLOB,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- RAG Evaluation Platform 测试表
CREATE TABLE IF NOT EXISTS rag_eval_dataset (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    description TEXT,
    status VARCHAR(20) DEFAULT 'active',
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS rag_eval_question (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    dataset_id BIGINT NOT NULL,
    query TEXT NOT NULL,
    expected_answer TEXT,
    expected_chunk_ids TEXT,
    relevant_kb_ids TEXT,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS rag_eval_run (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    run_id VARCHAR(64) NOT NULL UNIQUE,
    dataset_id BIGINT NOT NULL,
    status VARCHAR(20) DEFAULT 'running',
    metrics_json TEXT,
    config_json TEXT,
    total_questions INT DEFAULT 0,
    completed_questions INT DEFAULT 0,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    complete_time TIMESTAMP
);

CREATE TABLE IF NOT EXISTS rag_eval_result (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    run_id VARCHAR(64) NOT NULL,
    question_id BIGINT NOT NULL,
    query TEXT NOT NULL,
    generated_answer TEXT,
    retrieved_chunk_ids TEXT,
    metrics_json TEXT,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- A/B 实验平台测试表
CREATE TABLE IF NOT EXISTS ab_experiment (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(200) NOT NULL,
    type VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'draft',
    traffic_percent INT NOT NULL DEFAULT 0,
    start_time TIMESTAMP,
    end_time TIMESTAMP,
    created_by BIGINT NOT NULL,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS ab_experiment_variant (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    experiment_id BIGINT NOT NULL,
    name VARCHAR(100) NOT NULL,
    weight INT NOT NULL DEFAULT 0,
    model_name VARCHAR(100),
    temperature DOUBLE,
    prompt_template VARCHAR(100),
    rag_param_overrides CLOB,
    status VARCHAR(20) NOT NULL DEFAULT 'active',
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ab_experiment_event (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    experiment_id BIGINT NOT NULL,
    variant_id BIGINT NOT NULL,
    user_id BIGINT,
    session_id VARCHAR(64),
    event_type VARCHAR(20) NOT NULL,
    event_value DOUBLE,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 四级记忆层测试表
CREATE TABLE IF NOT EXISTS semantic_memory (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    memory_id VARCHAR(64) NOT NULL UNIQUE,
    user_id BIGINT,
    craft_id VARCHAR(64),
    kb_id BIGINT,
    category VARCHAR(50) DEFAULT 'fact',
    content TEXT NOT NULL,
    content_vector_id VARCHAR(100),
    source_type VARCHAR(30) DEFAULT 'extraction',
    weight DECIMAL(3,2) DEFAULT 1.00,
    status VARCHAR(20) DEFAULT 'ACTIVE',
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS episodic_memory (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    episode_id VARCHAR(64) NOT NULL UNIQUE,
    user_id BIGINT NOT NULL,
    craft_id VARCHAR(64) NOT NULL,
    task_type VARCHAR(50) DEFAULT 'GENERIC',
    step_id VARCHAR(64),
    step_name VARCHAR(200),
    goal TEXT,
    context_summary TEXT,
    result_summary TEXT,
    success INT NOT NULL DEFAULT 1,
    quality_score DECIMAL(3,2),
    tools_used TEXT,
    recalled_count INT DEFAULT 0,
    last_recalled_at TIMESTAMP,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS procedural_memory (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    strategy_id VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(200) NOT NULL,
    version VARCHAR(10) NOT NULL DEFAULT '1.0',
    task_type VARCHAR(50) NOT NULL,
    scope VARCHAR(20) DEFAULT 'GLOBAL',
    user_id BIGINT,
    description TEXT,
    prompt_template TEXT,
    parameters TEXT,
    tags TEXT,
    success_count INT NOT NULL DEFAULT 0,
    failure_count INT NOT NULL DEFAULT 0,
    hit_count INT DEFAULT 0,
    avg_quality_score DECIMAL(3,2),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    last_used_at TIMESTAMP,
    last_hit_at TIMESTAMP
);
CREATE TABLE IF NOT EXISTS craft_feedback (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    craft_id VARCHAR(64) NOT NULL,
    user_id BIGINT NOT NULL,
    rating INT,
    comment TEXT,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Agent 间通信消息表（Craft 协作相关测试依赖）
CREATE TABLE IF NOT EXISTS craft_agent_message (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    craft_id VARCHAR(64) NOT NULL,
    from_agent VARCHAR(50) NOT NULL,
    to_agent VARCHAR(50),
    message_type VARCHAR(20) NOT NULL DEFAULT 'TEXT',
    content CLOB NOT NULL,
    metadata CLOB,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Planner 进化日志表
CREATE TABLE IF NOT EXISTS planner_evolution_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    version VARCHAR(16) NOT NULL,
    previous_version VARCHAR(16),
    change_summary TEXT,
    change_details TEXT,
    success_rate_before DECIMAL(5,4),
    success_rate_after DECIMAL(5,4),
    avg_plan_time_delta_ms INT,
    trigger_reason VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    status VARCHAR(20) NOT NULL DEFAULT 'EXPERIMENTAL',
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    evolved_at TIMESTAMP
);

-- RBAC 权限系统表
CREATE TABLE IF NOT EXISTS sys_role (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    role_code VARCHAR(50) NOT NULL UNIQUE,
    role_name VARCHAR(100) NOT NULL,
    description VARCHAR(255),
    parent_role_id BIGINT,
    status INT NOT NULL DEFAULT 1,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS sys_permission (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    permission_code VARCHAR(50) NOT NULL UNIQUE,
    permission_name VARCHAR(100) NOT NULL,
    resource_type VARCHAR(30) NOT NULL,
    resource_id VARCHAR(100),
    action VARCHAR(20) NOT NULL,
    parent_id BIGINT,
    sort_order INT DEFAULT 0,
    status INT NOT NULL DEFAULT 1,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS sys_role_permission (
    role_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE IF NOT EXISTS sys_user_role (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    granted_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    granted_by BIGINT,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE IF NOT EXISTS sys_data_permission (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT,
    role_id BIGINT,
    resource_type VARCHAR(30) NOT NULL,
    resource_id VARCHAR(100),
    scope VARCHAR(20) NOT NULL,
    custom_rule VARCHAR(255),
    status INT NOT NULL DEFAULT 1,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);

-- LLM 成本追踪测试表
CREATE TABLE IF NOT EXISTS llm_usage_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    session_id VARCHAR(64),
    conversation_id BIGINT,
    model VARCHAR(50) NOT NULL,
    input_tokens INT NOT NULL DEFAULT 0,
    output_tokens INT NOT NULL DEFAULT 0,
    total_tokens INT NOT NULL DEFAULT 0,
    cost DECIMAL(10,6) NOT NULL DEFAULT 0,
    duration_ms INT NOT NULL DEFAULT 0,
    query_type VARCHAR(50) NOT NULL DEFAULT 'RAG',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS llm_budget (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL UNIQUE,
    monthly_budget DECIMAL(10,2) NOT NULL DEFAULT 100.00,
    used_amount DECIMAL(10,2) NOT NULL DEFAULT 0.00,
    alert_threshold DECIMAL(3,2) NOT NULL DEFAULT 0.80,
    reset_date DATE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- Graph RAG 知识图谱实体表（Neo4j 同步映射）
CREATE TABLE IF NOT EXISTS graph_entity (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    neo4j_id BIGINT,
    name VARCHAR(255) NOT NULL,
    entity_type VARCHAR(50) NOT NULL COMMENT 'PERSON/ORGANIZATION/LOCATION/CONCEPT/EVENT/PRODUCT',
    properties JSON,
    kb_id BIGINT,
    source_chunk_id BIGINT,
    confidence DECIMAL(3,2) DEFAULT 1.00,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_name (name),
    INDEX idx_entity_type (entity_type),
    INDEX idx_entity_kb_id (kb_id)
);

-- Graph RAG 知识图谱关系表
CREATE TABLE IF NOT EXISTS graph_relation (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    neo4j_id BIGINT,
    source_entity_id BIGINT NOT NULL,
    target_entity_id BIGINT NOT NULL,
    relation_type VARCHAR(50) NOT NULL COMMENT 'BELONGS_TO/WORKS_AT/LOCATED_IN/HAS_PART/IS_A/RELATED_TO/CAUSES',
    properties JSON,
    confidence DECIMAL(3,2) DEFAULT 1.00,
    kb_id BIGINT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_source (source_entity_id),
    INDEX idx_target (target_entity_id),
    INDEX idx_relation_type (relation_type),
    INDEX idx_relation_kb_id (kb_id)
);

-- 微调任务表
CREATE TABLE IF NOT EXISTS fine_tuning_job (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    model_name VARCHAR(64) NOT NULL COMMENT '模型名称',
    base_model VARCHAR(64) NOT NULL COMMENT '基础模型',
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING/TRAINING/COMPLETED/FAILED',
    dataset_path VARCHAR(512) COMMENT '训练数据集路径',
    lora_path VARCHAR(512) COMMENT 'LoRA 适配器路径',
    metrics JSON COMMENT '训练指标（loss, accuracy等）',
    started_at TIMESTAMP,
    completed_at TIMESTAMP,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS compliance_report (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    check_date DATE NOT NULL,
    total_items INT NOT NULL DEFAULT 0,
    passed_items INT NOT NULL DEFAULT 0,
    failed_items INT NOT NULL DEFAULT 0,
    risk_score DECIMAL(3,2) NOT NULL DEFAULT 0.00,
    details JSON,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS api_key (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    user_id BIGINT NOT NULL,
    api_key_hash VARCHAR(255) NOT NULL,
    api_key_prefix VARCHAR(20),
    name VARCHAR(100),
    scopes CLOB,
    last_used_at TIMESTAMP,
    expires_at TIMESTAMP,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uk_api_key_hash ON api_key (api_key_hash);

-- 多租户 & 计费系统测试表
CREATE TABLE IF NOT EXISTS subscription (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    user_id BIGINT NOT NULL,
    plan VARCHAR(32) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    token_quota BIGINT NOT NULL DEFAULT 0,
    used_tokens BIGINT NOT NULL DEFAULT 0,
    feature_quotas CLOB,
    seat_count INT NOT NULL DEFAULT 1,
    price DECIMAL(10,2) NOT NULL DEFAULT 0,
    billing_cycle VARCHAR(16) NOT NULL DEFAULT 'MONTHLY',
    auto_renew BOOLEAN NOT NULL DEFAULT true,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS billing_event (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    tenant_id VARCHAR(64) NOT NULL,
    user_id BIGINT NOT NULL,
    event_type VARCHAR(32) NOT NULL,
    resource_type VARCHAR(32) NOT NULL,
    resource_id VARCHAR(64),
    amount BIGINT NOT NULL DEFAULT 0,
    cost DECIMAL(10,6) NOT NULL DEFAULT 0,
    currency VARCHAR(8) NOT NULL DEFAULT 'CNY',
    status VARCHAR(16) NOT NULL DEFAULT 'SUCCESS',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 实时协作文档表（Phase 4）
CREATE TABLE IF NOT EXISTS collab_document (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    kb_id BIGINT NOT NULL COMMENT '关联知识库ID',
    content CLOB COMMENT '文档内容',
    yjs_state BLOB COMMENT 'Yjs二进制状态数据',
    version INT NOT NULL DEFAULT 1 COMMENT '文档版本号',
    last_editor BIGINT COMMENT '最后编辑者用户ID',
    last_edit_time TIMESTAMP COMMENT '最后编辑时间',
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    enabled BOOLEAN NOT NULL DEFAULT FALSE COMMENT '是否启用协作'
);

-- TTS 语音合成任务表（Phase 4）
CREATE TABLE IF NOT EXISTS tts_task (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_id VARCHAR(64) NOT NULL UNIQUE COMMENT '任务唯一标识',
    text CLOB NOT NULL COMMENT '原始文本',
    voice VARCHAR(100) NOT NULL DEFAULT 'zh-CN-XiaoxiaoNeural' COMMENT '语音ID',
    speed DOUBLE NOT NULL DEFAULT 1.0 COMMENT '语速',
    format VARCHAR(10) NOT NULL DEFAULT 'mp3' COMMENT '输出格式',
    engine VARCHAR(20) NOT NULL DEFAULT 'edge' COMMENT '引擎类型',
    audio_url VARCHAR(500) COMMENT '音频文件URL',
    audio_size BIGINT COMMENT '音频文件大小（字节）',
    duration_seconds INT COMMENT '音频时长（秒）',
    status VARCHAR(20) NOT NULL DEFAULT 'pending' COMMENT '状态',
    fail_reason CLOB COMMENT '失败原因',
    user_id BIGINT COMMENT '创建者用户ID',
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    cache_hit_count INT NOT NULL DEFAULT 0 COMMENT '缓存命中次数'
);

-- 水印记录表（Phase 4）
CREATE TABLE IF NOT EXISTS watermark_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    watermark_type VARCHAR(20) NOT NULL COMMENT '水印类型：text/image/c2pa',
    content_type VARCHAR(20) NOT NULL COMMENT '内容类型：text/image/audio/video',
    content_hash VARCHAR(64) COMMENT '内容哈希',
    user_id VARCHAR(64) COMMENT '用户ID（水印标识）',
    tenant_id VARCHAR(64) COMMENT '租户ID',
    generation_model VARCHAR(100) COMMENT '生成模型',
    generation_time TIMESTAMP COMMENT '生成时间',
    generation_params CLOB COMMENT '生成参数（JSON）',
    watermark_data CLOB COMMENT '水印数据（JSON）',
    c2pa_signature CLOB COMMENT 'C2PA签名数据',
    verify_result BOOLEAN COMMENT '是否验证通过',
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间'
);

-- 战略创新特性测试表（Agent Studio / Skills / Output Center / Wiki / Notes）
CREATE TABLE IF NOT EXISTS custom_agent (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    agent_key VARCHAR(64) NOT NULL,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    system_prompt CLOB,
    model_name VARCHAR(50) DEFAULT 'qwen-plus',
    temperature DECIMAL(3,2) DEFAULT 0.70,
    output_style VARCHAR(20) DEFAULT 'concise',
    kb_ids CLOB,
    tool_ids CLOB,
    reviewer_model VARCHAR(50),
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    user_id BIGINT NOT NULL,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_custom_agent_key ON custom_agent (agent_key);

CREATE TABLE IF NOT EXISTS skill (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    skill_key VARCHAR(64) NOT NULL,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    category VARCHAR(50) DEFAULT 'general',
    prompt_template CLOB,
    example_input CLOB,
    example_output CLOB,
    reference_docs CLOB,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    builtin INT NOT NULL DEFAULT 0,
    user_id BIGINT,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_skill_key ON skill (skill_key);

CREATE TABLE IF NOT EXISTS agent_skill_binding (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    agent_id BIGINT NOT NULL,
    skill_id BIGINT NOT NULL,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_agent_skill ON agent_skill_binding (agent_id, skill_id);

CREATE TABLE IF NOT EXISTS generated_output (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    output_key VARCHAR(64) NOT NULL,
    title VARCHAR(200) NOT NULL,
    output_type VARCHAR(32) NOT NULL,
    source_type VARCHAR(32) DEFAULT 'chat',
    source_id BIGINT,
    content CLOB,
    content_url VARCHAR(500),
    metadata CLOB,
    status VARCHAR(16) NOT NULL DEFAULT 'READY',
    user_id BIGINT NOT NULL,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_generated_output_key ON generated_output (output_key);

CREATE TABLE IF NOT EXISTS wiki (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    wiki_key VARCHAR(64) NOT NULL,
    name VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    cover_url VARCHAR(500),
    tags CLOB,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    user_id BIGINT NOT NULL,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_wiki_key ON wiki (wiki_key);

CREATE TABLE IF NOT EXISTS wiki_page (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    wiki_id BIGINT NOT NULL,
    parent_id BIGINT DEFAULT 0,
    title VARCHAR(200) NOT NULL,
    content CLOB,
    page_type VARCHAR(20) DEFAULT 'doc',
    ref_id BIGINT,
    sort_order INT NOT NULL DEFAULT 0,
    user_id BIGINT NOT NULL,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS note (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    note_key VARCHAR(64) NOT NULL,
    title VARCHAR(200) NOT NULL,
    content CLOB,
    summary VARCHAR(500),
    tags CLOB,
    kb_references CLOB,
    output_references CLOB,
    status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
    user_id BIGINT NOT NULL,
    create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    update_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    deleted INT NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX IF NOT EXISTS uk_note_key ON note (note_key);
