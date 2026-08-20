-- 系统用户表
CREATE TABLE IF NOT EXISTS sys_user (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    username VARCHAR(50) NOT NULL UNIQUE,              -- 用户名
    password VARCHAR(200) NOT NULL,                    -- 密码（BCrypt加密）
    status TINYINT DEFAULT 1,                          -- 状态 1:正常 0:禁用
    last_login_time DATETIME,                          -- 最后登录时间
    last_login_ip VARCHAR(50),                         -- 最后登录IP
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),  -- 创建时间
    updated_time DATETIME DEFAULT (datetime('now', 'localtime'))   -- 更新时间
);

-- 登录Token表
CREATE TABLE IF NOT EXISTS sys_login_token (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id BIGINT NOT NULL,                           -- 关联用户ID
    token VARCHAR(500) NOT NULL,                       -- JWT Token
    device_id VARCHAR(100),                            -- 设备标识（User-Agent哈希）
    login_ip VARCHAR(50),                              -- 登录IP
    expire_time DATETIME NOT NULL,                     -- 过期时间
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),  -- 创建时间
    updated_time DATETIME DEFAULT (datetime('now', 'localtime')),  -- 更新时间
    FOREIGN KEY (user_id) REFERENCES sys_user(id)
);

-- 索引
CREATE INDEX IF NOT EXISTS idx_sys_user_username ON sys_user(username);
CREATE INDEX IF NOT EXISTS idx_sys_login_token_user_id ON sys_login_token(user_id);
CREATE INDEX IF NOT EXISTS idx_sys_login_token_token ON sys_login_token(token);
CREATE INDEX IF NOT EXISTS idx_sys_login_token_expire_time ON sys_login_token(expire_time);

-- 触发器
CREATE TRIGGER IF NOT EXISTS update_sys_user_time
AFTER UPDATE ON sys_user
BEGIN
    UPDATE sys_user SET updated_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;
CREATE TRIGGER IF NOT EXISTS update_sys_login_token_time
AFTER UPDATE ON sys_login_token
BEGIN
    UPDATE sys_login_token SET updated_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;
-- 闲鱼账号表
CREATE TABLE IF NOT EXISTS xianyu_account (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    account_note VARCHAR(100),                    -- 闲鱼账号备注
    unb VARCHAR(100),                             -- UNB标识
    device_id VARCHAR(100),                       -- 设备ID（UUID格式-用户ID，用于WebSocket连接）
    status TINYINT DEFAULT 1,                     -- 账号状态 1:正常 -1:需要手机号验证
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),  -- 创建时间
    updated_time DATETIME DEFAULT (datetime('now', 'localtime'))   -- 更新时间
);

-- 闲鱼Cookie表
CREATE TABLE IF NOT EXISTS xianyu_cookie (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    xianyu_account_id BIGINT NOT NULL,            -- 关联的闲鱼账号ID
    cookie_text TEXT,                             -- 完整的Cookie字符串
    m_h5_tk VARCHAR(500),                         -- _m_h5_tk token（用于API签名）
    cookie_status TINYINT DEFAULT 1,              -- Cookie状态 1:有效 2:过期 3:失效
    expire_time DATETIME,                         -- 过期时间
    websocket_token TEXT,                         -- WebSocket accessToken
    token_expire_time INTEGER,                    -- Token过期时间戳（毫秒）
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),  -- 创建时间
    updated_time DATETIME DEFAULT (datetime('now', 'localtime')),  -- 更新时间
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

-- 创建索引
CREATE INDEX IF NOT EXISTS idx_account_unb ON xianyu_account(unb);
CREATE INDEX IF NOT EXISTS idx_cookie_account_id ON xianyu_cookie(xianyu_account_id);
CREATE UNIQUE INDEX IF NOT EXISTS idx_cookie_account_id_unique ON xianyu_cookie(xianyu_account_id);
CREATE INDEX IF NOT EXISTS idx_cookie_status ON xianyu_cookie(cookie_status);
CREATE INDEX IF NOT EXISTS idx_token_expire_time ON xianyu_cookie(token_expire_time);

-- 创建更新时间触发器（SQLite不支持ON UPDATE CURRENT_TIMESTAMP，需要用触发器）
-- 注意：触发器使用特殊分隔符 $$
CREATE TRIGGER IF NOT EXISTS update_xianyu_account_time 
AFTER UPDATE ON xianyu_account
BEGIN
    UPDATE xianyu_account SET updated_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;
CREATE TRIGGER IF NOT EXISTS update_xianyu_cookie_time 
AFTER UPDATE ON xianyu_cookie
BEGIN
    UPDATE xianyu_cookie SET updated_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;
-- 闲鱼商品信息表
CREATE TABLE IF NOT EXISTS xianyu_goods (
    id BIGINT PRIMARY KEY,                        -- 表ID（使用雪花ID）
    xy_good_id VARCHAR(100) NOT NULL,             -- 闲鱼商品ID
    xianyu_account_id BIGINT,                     -- 关联的闲鱼账号ID
    title VARCHAR(500),                           -- 商品标题
    cover_pic TEXT,                               -- 封面图片URL
    info_pic TEXT,                                -- 商品详情图片（JSON数组）
    detail_info TEXT,                             -- 商品详情信息（预留字段）
    detail_url TEXT,                              -- 商品详情页URL
    sold_price VARCHAR(50),                           -- 商品价格
    sku_count INTEGER DEFAULT 0,                     -- SKU数量
    status TINYINT DEFAULT 0,                         -- 商品状态 0:在售 1:已下架 2:已售出
    remark TEXT,                                    -- 内部备注（仅本地展示，不展示给买家）
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),  -- 创建时间
    updated_time DATETIME DEFAULT (datetime('now', 'localtime')),  -- 更新时间
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

-- 创建商品表索引
CREATE UNIQUE INDEX IF NOT EXISTS idx_goods_xy_good_id ON xianyu_goods(xy_good_id);
CREATE INDEX IF NOT EXISTS idx_goods_status ON xianyu_goods(status);
CREATE INDEX IF NOT EXISTS idx_goods_account_id ON xianyu_goods(xianyu_account_id);

-- 创建商品表更新时间触发器
CREATE TRIGGER IF NOT EXISTS update_xianyu_goods_time
AFTER UPDATE ON xianyu_goods
BEGIN
    UPDATE xianyu_goods SET updated_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;
-- 闲鱼聊天消息表
CREATE TABLE IF NOT EXISTS xianyu_chat_message (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    
    -- 关联信息
    xianyu_account_id BIGINT NOT NULL,            -- 关联的闲鱼账号ID
    
    -- WebSocket消息字段
    lwp VARCHAR(50),                              -- websocket消息类型，比如："/s/para"
    pnm_id VARCHAR(100) NOT NULL,                 -- 对应的消息pnmid，比如："3813496236127.PNM"（字段1.3）
    s_id VARCHAR(100),                            -- 消息聊天框id，比如："55435931514@goofish"（字段1.2）
    
    -- 消息内容
    content_type INTEGER,                         -- 消息类别，contentType=1用户消息，32系统消息（字段1.6.3.5中的contentType）
    msg_content TEXT,                             -- 消息内容，对应1.10.reminderContent
    
    -- 发送者信息
    sender_user_name VARCHAR(200),                -- 发送者用户名称，对应1.10.reminderTitle
    sender_user_id VARCHAR(100),                  -- 发送者用户id，对应1.10.senderUserId
    sender_app_v VARCHAR(50),                     -- 发送者app版本，对应1.10._appVersion
    sender_os_type VARCHAR(20),                   -- 发送者系统版本，对应1.10._platform
    
    -- 消息链接
    reminder_url TEXT,                            -- 消息链接，对应1.10.reminderUrl
    xy_goods_id VARCHAR(100),                     -- 闲鱼商品ID，从reminder_url中的itemId参数解析
    
    -- 完整消息体
    complete_msg TEXT NOT NULL,                   -- 完整的消息体JSON
    message_source VARCHAR(20) NOT NULL DEFAULT 'WEBSOCKET', -- WEBSOCKET/REMOTE_HISTORY/LOCAL_SENT
    
    -- 时间信息
    message_time BIGINT,                          -- 消息时间戳（毫秒，字段1.5）
    create_time DATETIME DEFAULT (datetime('now', 'localtime')),  -- 创建时间
    
    -- 外键约束
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

-- 创建聊天消息表索引
CREATE INDEX IF NOT EXISTS idx_chat_message_account_id ON xianyu_chat_message(xianyu_account_id);
CREATE INDEX IF NOT EXISTS idx_chat_message_pnm_id ON xianyu_chat_message(pnm_id);
CREATE INDEX IF NOT EXISTS idx_chat_message_s_id ON xianyu_chat_message(s_id);
CREATE INDEX IF NOT EXISTS idx_chat_message_sender_user_id ON xianyu_chat_message(sender_user_id);
CREATE INDEX IF NOT EXISTS idx_chat_message_content_type ON xianyu_chat_message(content_type);
CREATE INDEX IF NOT EXISTS idx_chat_message_time ON xianyu_chat_message(message_time);
CREATE INDEX IF NOT EXISTS idx_chat_message_goods_id ON xianyu_chat_message(xy_goods_id);
CREATE INDEX IF NOT EXISTS idx_chat_message_poll
ON xianyu_chat_message(xianyu_account_id, message_source, message_time);

-- 创建唯一索引，防止重复消息
CREATE UNIQUE INDEX IF NOT EXISTS idx_chat_message_unique 
ON xianyu_chat_message(xianyu_account_id, pnm_id);

-- 闲鱼远端会话缓存。会话 cid 与消息 pnm_id/messageId 是不同维度。
CREATE TABLE IF NOT EXISTS xianyu_chat_conversation (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    xianyu_account_id BIGINT NOT NULL,
    cid VARCHAR(100) NOT NULL,
    session_type INTEGER,
    peer_user_id VARCHAR(100),
    peer_user_name VARCHAR(200),
    peer_avatar TEXT,
    xy_goods_id VARCHAR(100),
    goods_title TEXT,
    goods_image TEXT,
    last_message_id VARCHAR(100),
    last_message TEXT,
    last_content_type INTEGER,
    last_message_time BIGINT,
    unread_count INTEGER DEFAULT 0,
    top_rank BIGINT DEFAULT 0,
    visible TINYINT DEFAULT 1,
    remote_cursor BIGINT,
    synced_at BIGINT,
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

CREATE UNIQUE INDEX IF NOT EXISTS idx_chat_conversation_account_cid
ON xianyu_chat_conversation(xianyu_account_id, cid);
CREATE INDEX IF NOT EXISTS idx_chat_conversation_last_time
ON xianyu_chat_conversation(xianyu_account_id, last_message_time);

-- 商品配置表
CREATE TABLE IF NOT EXISTS xianyu_goods_config (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    xianyu_account_id BIGINT NOT NULL,                -- 闲鱼账号ID
    xianyu_goods_id BIGINT,                           -- 本地闲鱼商品ID
    xy_goods_id VARCHAR(100) NOT NULL,                -- 闲鱼的商品ID
    xianyu_auto_delivery_on TINYINT DEFAULT 0,        -- 自动发货开关：1-开启，0-关闭，默认关闭
    xianyu_auto_reply_on TINYINT DEFAULT 0,           -- AI回复开关：1-开启，0-关闭，默认关闭
    xianyu_auto_reply_context_on TINYINT DEFAULT 1,   -- 携带上下文开关：1-开启，0-关闭，默认开启，跟随AI回复开关
    xianyu_keyword_reply_on TINYINT DEFAULT 0,        -- 关键词回复开关：1-开启，0-关闭，默认关闭
    human_intervention_on TINYINT DEFAULT 0,          -- 人工干预开关：1-开启，0-关闭，默认关闭。开启后延时任务到期时若卖家已人工回复则取消自动回复
    human_intervention_minutes INTEGER DEFAULT 10,    -- 人工干预不回复持续时间（分钟），默认10
    fixed_material TEXT,                              -- 固定资料（用于AI自动回复）
    create_time DATETIME DEFAULT (datetime('now', 'localtime')),   -- 创建时间
    update_time DATETIME DEFAULT (datetime('now', 'localtime')),   -- 更新时间
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

-- 创建商品配置表索引
CREATE INDEX IF NOT EXISTS idx_goods_config_account_id ON xianyu_goods_config(xianyu_account_id);
CREATE INDEX IF NOT EXISTS idx_goods_config_xy_goods_id ON xianyu_goods_config(xy_goods_id);
CREATE UNIQUE INDEX IF NOT EXISTS idx_goods_config_unique ON xianyu_goods_config(xianyu_account_id, xy_goods_id);

-- 创建商品配置表更新时间触发器
CREATE TRIGGER IF NOT EXISTS update_xianyu_goods_config_time
AFTER UPDATE ON xianyu_goods_config
BEGIN
    UPDATE xianyu_goods_config SET update_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;
-- 闲鱼订单表（用于订单管理和买家订单查询）
CREATE TABLE IF NOT EXISTS xianyu_order (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    xianyu_account_id BIGINT NOT NULL,                -- 关联的闲鱼账号ID
    order_id VARCHAR(100),                            -- 订单ID
    xy_goods_id VARCHAR(100),                         -- 闲鱼商品ID
    goods_title VARCHAR(500),                         -- 商品标题
    buyer_user_id VARCHAR(100),                       -- 买家用户ID
    buyer_user_name VARCHAR(200),                     -- 买家用户名
    seller_user_id VARCHAR(100),                      -- 卖家用户ID
    seller_user_name VARCHAR(200),                    -- 卖家用户名
    order_status INTEGER,                             -- 订单状态：1-待付款，2-待发货，3-已发货，4-已完成，5-已取消
    order_status_text VARCHAR(100),                   -- 订单状态文本
    order_amount BIGINT,                              -- 订单金额（单位：分）
    order_amount_text VARCHAR(50),                    -- 订单金额文本
    pnm_id VARCHAR(100),                              -- 关联的消息pnmid
    s_id VARCHAR(100),                                -- 关联的会话ID
    reminder_url TEXT,                                -- 消息链接
    order_create_time BIGINT,                         -- 订单创建时间戳（毫秒）
    order_pay_time BIGINT,                            -- 订单支付时间戳（毫秒）
    order_delivery_time BIGINT,                       -- 订单发货时间戳（毫秒）
    order_complete_time BIGINT,                       -- 订单完成时间戳（毫秒）
    complete_msg TEXT,                                -- 完整的消息体JSON
    confirm_receipt_sent INTEGER DEFAULT 0,           -- 是否已发送确认收货提醒: 0=未发送, 1=已发送
    create_time DATETIME DEFAULT (datetime('now', 'localtime')),  -- 创建时间
    update_time DATETIME DEFAULT (datetime('now', 'localtime')),  -- 更新时间
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

-- 创建订单表索引
CREATE INDEX IF NOT EXISTS idx_xianyu_order_account_id ON xianyu_order(xianyu_account_id);
CREATE INDEX IF NOT EXISTS idx_xianyu_order_order_id ON xianyu_order(order_id);
CREATE INDEX IF NOT EXISTS idx_xianyu_order_xy_goods_id ON xianyu_order(xy_goods_id);
CREATE INDEX IF NOT EXISTS idx_xianyu_order_buyer_user_id ON xianyu_order(buyer_user_id);
CREATE INDEX IF NOT EXISTS idx_xianyu_order_status ON xianyu_order(order_status);
CREATE INDEX IF NOT EXISTS idx_xianyu_order_create_time ON xianyu_order(order_create_time);

-- 创建唯一索引，防止重复订单
CREATE UNIQUE INDEX IF NOT EXISTS idx_xianyu_order_unique 
ON xianyu_order(xianyu_account_id, order_id);

-- 创建订单表更新时间触发器
CREATE TRIGGER IF NOT EXISTS update_xianyu_order_time
AFTER UPDATE ON xianyu_order
BEGIN
    UPDATE xianyu_order SET update_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;

-- 商品自动发货配置表
CREATE TABLE IF NOT EXISTS xianyu_goods_auto_delivery_config (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    xianyu_account_id BIGINT NOT NULL,                -- 闲鱼账号ID
    xianyu_goods_id BIGINT,                           -- 本地闲鱼商品ID
    xy_goods_id VARCHAR(100) NOT NULL,                -- 闲鱼的商品ID
    delivery_mode TINYINT DEFAULT 1,                  -- 发货模式：1-自动发货，2-卡密发货，3-自定义发货
    sku_id VARCHAR(32),                              -- SKU ID，NULL表示商品级别配置（无SKU或默认）
    sku_name VARCHAR(200),                            -- SKU名称，如"新号"、"30级"
    auto_delivery_content TEXT,                       -- 自动发货的文本内容
    kami_config_ids TEXT,                             -- 卡密发货：绑定的卡密配置ID列表（逗号分隔）
    kami_delivery_template TEXT,                      -- 卡密发货文案模板，使用{kmKey}占位符替换卡密内容
    auto_delivery_image_url TEXT,                     -- 自动发货图片URL
    auto_confirm_shipment TINYINT DEFAULT 0,          -- 自动确认发货开关：0-关闭，1-开启
    rag_delay_seconds INTEGER DEFAULT 15,             -- 自动回复延时秒数（RAG回复延时）
    create_time DATETIME DEFAULT (datetime('now', 'localtime')),   -- 创建时间
    update_time DATETIME DEFAULT (datetime('now', 'localtime')),   -- 更新时间
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

-- 创建自动发货配置表索引
CREATE INDEX IF NOT EXISTS idx_auto_delivery_config_account_id ON xianyu_goods_auto_delivery_config(xianyu_account_id);
CREATE INDEX IF NOT EXISTS idx_auto_delivery_config_xy_goods_id ON xianyu_goods_auto_delivery_config(xy_goods_id);
DROP INDEX IF EXISTS idx_auto_delivery_config_unique;
UPDATE xianyu_goods_auto_delivery_config SET sku_id = NULL WHERE sku_id = '';
CREATE UNIQUE INDEX IF NOT EXISTS idx_auto_delivery_config_unique_v2 ON xianyu_goods_auto_delivery_config(xianyu_account_id, xy_goods_id, COALESCE(sku_id, ''));

-- 创建自动发货配置表更新时间触发器
CREATE TRIGGER IF NOT EXISTS update_xianyu_goods_auto_delivery_config_time
AFTER UPDATE ON xianyu_goods_auto_delivery_config
BEGIN
    UPDATE xianyu_goods_auto_delivery_config SET update_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;
-- 商品订单表
CREATE TABLE IF NOT EXISTS xianyu_goods_order (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    xianyu_account_id BIGINT NOT NULL,                -- 闲鱼账号ID
    xianyu_goods_id BIGINT,                           -- 本地闲鱼商品ID
    xy_goods_id VARCHAR(100) NOT NULL,                -- 闲鱼的商品ID
    pnm_id VARCHAR(100) NOT NULL,                     -- 消息pnmid，用于防止重复
    order_id VARCHAR(100),                            -- 订单ID
    buyer_user_id VARCHAR(100),                       -- 买家用户ID
    buyer_user_name VARCHAR(256),                     -- 买家用户名
    sid VARCHAR(200),                                 -- 会话ID（用于WebSocket发送消息的cid）
    content TEXT,                                     -- 发货消息内容
    state TINYINT DEFAULT 0,                          -- 发货是否成功: 1-成功, 0-待发货, -1-失败
    fail_reason VARCHAR(500),                         -- 失败理由
    confirm_state TINYINT DEFAULT 0,                  -- 确认发货状态: 0-未确认, 1-已确认
    create_time DATETIME DEFAULT (datetime('now', 'localtime')),  -- 创建时间(本地时间)
    goods_title VARCHAR(256),                        -- 商品标题
    sku_name VARCHAR(200),                           -- SKU名称，如"新号"、"30级"
    order_create_time VARCHAR(50),                   -- 下单时间
    pay_success_time VARCHAR(50),                    -- 付款时间
    consign_time VARCHAR(50),                        -- 发货时间
    total_price VARCHAR(20),                         -- 订单金额
    buy_num INTEGER,                                 -- 购买数量
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

-- 创建订单表索引
CREATE INDEX IF NOT EXISTS idx_goods_order_account_id ON xianyu_goods_order(xianyu_account_id);
CREATE INDEX IF NOT EXISTS idx_goods_order_xy_goods_id ON xianyu_goods_order(xy_goods_id);
CREATE INDEX IF NOT EXISTS idx_goods_order_state ON xianyu_goods_order(state);
CREATE INDEX IF NOT EXISTS idx_goods_order_create_time ON xianyu_goods_order(create_time);
CREATE INDEX IF NOT EXISTS idx_goods_order_pnm_id ON xianyu_goods_order(pnm_id);
CREATE INDEX IF NOT EXISTS idx_goods_order_order_id ON xianyu_goods_order(order_id);

-- 创建唯一索引，防止同一消息重复
CREATE UNIQUE INDEX IF NOT EXISTS idx_goods_order_unique 
ON xianyu_goods_order(xianyu_account_id, pnm_id);

-- 商品自动回复记录表
CREATE TABLE IF NOT EXISTS xianyu_goods_auto_reply_record (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    xianyu_account_id BIGINT NOT NULL,                -- 闲鱼账号ID
    xianyu_goods_id BIGINT,                           -- 本地闲鱼商品ID
    xy_goods_id VARCHAR(100) NOT NULL,                -- 闲鱼的商品ID
    s_id VARCHAR(100),                                -- 会话ID（用于延时任务去重）
    pnm_id VARCHAR(100),                              -- 触发回复的消息pnmId
    buyer_user_id VARCHAR(100),                       -- 买家用户ID
    buyer_user_name VARCHAR(200),                     -- 买家用户名
    buyer_message TEXT,                               -- 买家消息内容
    reply_content TEXT,                               -- 回复消息内容
    reply_type TINYINT DEFAULT 1,                     -- 回复类型：1-关键词匹配，2-RAG智能回复
    matched_keyword VARCHAR(200),                     -- 匹配的关键词
    trigger_context TEXT,                             -- 触发上下文JSON（包含触发消息列表和RAG命中资料列表）
    state TINYINT DEFAULT 0,                          -- 状态：0-待回复，1-成功，-1-失败
    create_time DATETIME DEFAULT (datetime('now', 'localtime')),   -- 创建时间
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

-- 创建自动回复记录表索引
CREATE INDEX IF NOT EXISTS idx_auto_reply_record_account_id ON xianyu_goods_auto_reply_record(xianyu_account_id);
CREATE INDEX IF NOT EXISTS idx_auto_reply_record_xy_goods_id ON xianyu_goods_auto_reply_record(xy_goods_id);
CREATE INDEX IF NOT EXISTS idx_auto_reply_record_state ON xianyu_goods_auto_reply_record(state);
CREATE INDEX IF NOT EXISTS idx_auto_reply_record_create_time ON xianyu_goods_auto_reply_record(create_time);
CREATE INDEX IF NOT EXISTS idx_auto_reply_record_s_id ON xianyu_goods_auto_reply_record(s_id);
CREATE INDEX IF NOT EXISTS idx_auto_reply_record_pnm_id ON xianyu_goods_auto_reply_record(pnm_id);
-- 创建唯一索引，防止同一会话重复回复（用于延时任务去重）
CREATE UNIQUE INDEX IF NOT EXISTS idx_auto_reply_record_unique 
ON xianyu_goods_auto_reply_record(xianyu_account_id, s_id, pnm_id);


-- 操作日志表
CREATE TABLE IF NOT EXISTS xianyu_operation_log (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    xianyu_account_id BIGINT,                        -- 账号ID
    operation_type VARCHAR(50),                      -- 操作类型
    operation_module VARCHAR(100),                   -- 操作模块
    operation_desc VARCHAR(500),                     -- 操作描述
    operation_status TINYINT,                        -- 操作状态：1-成功，0-失败，2-部分成功
    target_type VARCHAR(50),                         -- 目标类型
    target_id VARCHAR(100),                          -- 目标ID
    request_params TEXT,                             -- 请求参数（JSON格式）
    response_result TEXT,                            -- 响应结果（JSON格式）
    error_message TEXT,                              -- 错误信息
    ip_address VARCHAR(50),                          -- IP地址
    user_agent VARCHAR(500),                         -- 浏览器UA
    duration_ms INTEGER,                             -- 操作耗时（毫秒）
    create_time BIGINT,                              -- 创建时间（时间戳，毫秒）
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

-- 创建操作日志表索引
CREATE INDEX IF NOT EXISTS idx_operation_log_account_id ON xianyu_operation_log(xianyu_account_id);
CREATE INDEX IF NOT EXISTS idx_operation_log_type ON xianyu_operation_log(operation_type);
CREATE INDEX IF NOT EXISTS idx_operation_log_status ON xianyu_operation_log(operation_status);
CREATE INDEX IF NOT EXISTS idx_operation_log_create_time ON xianyu_operation_log(create_time);

-- 系统配置表
CREATE TABLE IF NOT EXISTS xianyu_sys_setting (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    setting_key VARCHAR(100) NOT NULL UNIQUE,              -- 配置键
    setting_value TEXT,                                     -- 配置值
    setting_desc VARCHAR(500),                              -- 配置描述
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),  -- 创建时间
    updated_time DATETIME DEFAULT (datetime('now', 'localtime'))   -- 更新时间
);

-- 创建系统配置表索引
CREATE UNIQUE INDEX IF NOT EXISTS idx_sys_setting_key ON xianyu_sys_setting(setting_key);

-- 创建系统配置表更新时间触发器
CREATE TRIGGER IF NOT EXISTS update_xianyu_sys_setting_time
AFTER UPDATE ON xianyu_sys_setting
BEGIN
    UPDATE xianyu_sys_setting SET updated_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;
-- 初始化系统配置数据
INSERT OR IGNORE INTO xianyu_sys_setting (setting_key, setting_value, setting_desc)
VALUES ('sys_prompt', '你是一个闲鱼卖家，你叫肥极喵，不要回复的像AI，简短回答
参考相关信息回答,不要乱回答,不知道就换不同语气回复提示用户详细点询问', 'AI智能回复的系统提示词');

-- AI API Key配置（初始为空，用户在前端设置页面配置后生效）
INSERT OR IGNORE INTO xianyu_sys_setting (setting_key, setting_value, setting_desc)
VALUES ('ai_api_key', '', 'AI服务的API Key（配置后立即生效，无需重启）');

-- AI API Base URL配置
INSERT OR IGNORE INTO xianyu_sys_setting (setting_key, setting_value, setting_desc)
VALUES ('ai_base_url', 'https://dashscope.aliyuncs.com/compatible-mode', 'AI服务的API Base URL');

-- AI 模型配置
INSERT OR IGNORE INTO xianyu_sys_setting (setting_key, setting_value, setting_desc)
VALUES ('ai_model', 'deepseek-v3', 'AI对话模型名称');

-- 邮件通知开关配置
INSERT OR IGNORE INTO xianyu_sys_setting (setting_key, setting_value, setting_desc)
VALUES ('email_notify_ws_disconnect_enabled', '0', 'WebSocket断连邮件通知开关：0-关闭，1-开启');

INSERT OR IGNORE INTO xianyu_sys_setting (setting_key, setting_value, setting_desc)
VALUES ('email_notify_cookie_expire_enabled', '0', 'Cookie过期邮件通知开关：0-关闭，1-开启');

-- 卡密配置表
CREATE TABLE IF NOT EXISTS xianyu_kami_config (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    xianyu_account_id BIGINT NOT NULL,                -- 闲鱼账号ID
    alias_name VARCHAR(200),                          -- 别名
    alert_enabled TINYINT DEFAULT 0,                  -- 预警开关：0-关闭，1-开启
    alert_threshold_type TINYINT DEFAULT 1,           -- 预警阈值类型：1-数量，2-百分比
    alert_threshold_value INTEGER DEFAULT 10,         -- 预警阈值数值
    alert_email VARCHAR(200),                         -- 预警接收邮箱
    total_count INTEGER DEFAULT 0,                    -- 卡密总数（冗余计数，方便查询）
    used_count INTEGER DEFAULT 0,                     -- 已使用数量（冗余计数）
    create_time DATETIME DEFAULT (datetime('now', 'localtime')),
    update_time DATETIME DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

CREATE INDEX IF NOT EXISTS idx_kami_config_account_id ON xianyu_kami_config(xianyu_account_id);

CREATE TRIGGER IF NOT EXISTS update_xianyu_kami_config_time
AFTER UPDATE ON xianyu_kami_config
BEGIN
    UPDATE xianyu_kami_config SET update_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;

-- 卡密明细表
CREATE TABLE IF NOT EXISTS xianyu_kami_item (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    kami_config_id BIGINT NOT NULL,                   -- 关联卡密配置ID
    kami_content TEXT NOT NULL,                        -- 卡密内容
    status TINYINT DEFAULT 0,                         -- 状态：0-未使用，1-已使用
    order_id VARCHAR(100),                            -- 使用该卡密的订单ID
    used_time DATETIME,                               -- 使用时间
    sort_order INTEGER DEFAULT 0,                     -- 排序号（顺序发货时使用）
    create_time DATETIME DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (kami_config_id) REFERENCES xianyu_kami_config(id)
);

CREATE INDEX IF NOT EXISTS idx_kami_item_config_id ON xianyu_kami_item(kami_config_id);
CREATE INDEX IF NOT EXISTS idx_kami_item_status ON xianyu_kami_item(status);
CREATE INDEX IF NOT EXISTS idx_kami_item_config_status ON xianyu_kami_item(kami_config_id, status);

-- 卡密使用记录表
CREATE TABLE IF NOT EXISTS xianyu_kami_usage_record (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    kami_config_id BIGINT NOT NULL,                   -- 关联卡密配置ID
    kami_item_id BIGINT NOT NULL,                     -- 关联卡密明细ID
    xianyu_account_id BIGINT NOT NULL,                -- 闲鱼账号ID
    xy_goods_id VARCHAR(100),                         -- 闲鱼商品ID
    order_id VARCHAR(100),                            -- 订单ID
    buyer_user_id VARCHAR(100),                       -- 买家用户ID
    buyer_user_name VARCHAR(256),                     -- 买家用户名
    kami_content TEXT NOT NULL,                        -- 发出的卡密内容
    create_time DATETIME DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (kami_config_id) REFERENCES xianyu_kami_config(id),
    FOREIGN KEY (kami_item_id) REFERENCES xianyu_kami_item(id)
);

CREATE INDEX IF NOT EXISTS idx_kami_usage_config_id ON xianyu_kami_usage_record(kami_config_id);
CREATE INDEX IF NOT EXISTS idx_kami_usage_order_id ON xianyu_kami_usage_record(order_id);
CREATE INDEX IF NOT EXISTS idx_kami_usage_account_id ON xianyu_kami_usage_record(xianyu_account_id);
CREATE UNIQUE INDEX IF NOT EXISTS idx_kami_usage_unique ON xianyu_kami_usage_record(kami_item_id, order_id);

-- 商品关键词回复规则表
CREATE TABLE IF NOT EXISTS xianyu_keyword_reply_rule (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    xianyu_account_id BIGINT NOT NULL,                -- 闲鱼账号ID
    xy_goods_id VARCHAR(100) NOT NULL,                -- 闲鱼的商品ID
    keyword VARCHAR(200) NOT NULL,                    -- 匹配关键词
    match_mode INTEGER DEFAULT 1,                     -- 匹配模式: 1=模糊匹配, 2=精准匹配
    is_fallback INTEGER DEFAULT 0,                    -- 是否为未匹配兜底规则: 0=否, 1=是
    create_time DATETIME DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

CREATE INDEX IF NOT EXISTS idx_keyword_rule_account_id ON xianyu_keyword_reply_rule(xianyu_account_id);
CREATE INDEX IF NOT EXISTS idx_keyword_rule_goods_id ON xianyu_keyword_reply_rule(xy_goods_id);
CREATE UNIQUE INDEX IF NOT EXISTS idx_keyword_rule_unique ON xianyu_keyword_reply_rule(xianyu_account_id, xy_goods_id, keyword) WHERE is_fallback = 0;

-- 商品关键词回复内容表
CREATE TABLE IF NOT EXISTS xianyu_keyword_reply_content (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    rule_id BIGINT NOT NULL,                          -- 关联关键词规则ID
    reply_text TEXT,                                  -- 回复文本内容
    reply_image_url TEXT,                             -- 回复图片URL
    create_time DATETIME DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (rule_id) REFERENCES xianyu_keyword_reply_rule(id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_keyword_content_rule_id ON xianyu_keyword_reply_content(rule_id);

-- 商品SKU表
CREATE TABLE IF NOT EXISTS xianyu_goods_sku (
    id VARCHAR(32) PRIMARY KEY,                      -- 表ID
    xy_goods_id VARCHAR(100) NOT NULL,               -- 闲鱼商品ID
    sku_id VARCHAR(32),                              -- 闲鱼SKU ID，无SKU时为NULL
    price INTEGER,                                   -- SKU价格（分）
    quantity INTEGER DEFAULT 0,                      -- SKU库存数量
    property_text VARCHAR(500),                      -- SKU属性文本，如"等级:新号"
    property_id INTEGER,                             -- 属性ID
    value_id INTEGER,                                -- 属性值ID
    value_text VARCHAR(200),                         -- 属性值文本，如"新号"、"30级"
    property_sort_order INTEGER DEFAULT 0,           -- 属性排序
    value_sort_order INTEGER DEFAULT 0,              -- 属性值排序
    features TEXT,                                   -- SKU特征JSON
    xianyu_account_id BIGINT,                        -- 关联的闲鱼账号ID
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),
    updated_time DATETIME DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

CREATE INDEX IF NOT EXISTS idx_goods_sku_xy_goods_id ON xianyu_goods_sku(xy_goods_id);
CREATE INDEX IF NOT EXISTS idx_goods_sku_sku_id ON xianyu_goods_sku(sku_id);
CREATE UNIQUE INDEX IF NOT EXISTS idx_goods_sku_unique ON xianyu_goods_sku(xy_goods_id, sku_id);

CREATE TRIGGER IF NOT EXISTS update_xianyu_goods_sku_time
AFTER UPDATE ON xianyu_goods_sku
BEGIN
    UPDATE xianyu_goods_sku SET updated_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;

-- 商品SKU属性维度表
CREATE TABLE IF NOT EXISTS xianyu_goods_sku_property (
    id VARCHAR(32) PRIMARY KEY,
    xy_goods_id VARCHAR(100) NOT NULL,
    property_id INTEGER NOT NULL,
    property_text VARCHAR(200) NOT NULL,
    property_sort_order INTEGER DEFAULT 0,
    value_id INTEGER NOT NULL,
    value_text VARCHAR(200) NOT NULL,
    value_sort_order INTEGER DEFAULT 0,
    xianyu_account_id BIGINT,
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),
    updated_time DATETIME DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_sku_property_goods_id ON xianyu_goods_sku_property(xy_goods_id);
CREATE UNIQUE INDEX IF NOT EXISTS idx_sku_property_unique ON xianyu_goods_sku_property(xy_goods_id, property_id, value_id);

CREATE TRIGGER IF NOT EXISTS update_xianyu_goods_sku_property_time
AFTER UPDATE ON xianyu_goods_sku_property
BEGIN
    UPDATE xianyu_goods_sku_property SET updated_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;

-- 人工干预记录表
CREATE TABLE IF NOT EXISTS xianyu_human_intervention_record (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    xianyu_account_id BIGINT NOT NULL,
    xy_goods_id VARCHAR(100) NOT NULL,
    s_id VARCHAR(200) NOT NULL,
    end_time DATETIME NOT NULL,
    created_time DATETIME DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_human_intervention_s_id ON xianyu_human_intervention_record(s_id);
CREATE INDEX IF NOT EXISTS idx_human_intervention_end_time ON xianyu_human_intervention_record(end_time);

-- 商机发现模块 - 商机商品表
CREATE TABLE IF NOT EXISTS opportunity_product (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    title VARCHAR(500) NOT NULL,                      -- 商品标题
    price DECIMAL(10,2),                              -- 商品价格
    image_url TEXT,                                    -- 商品图片URL
    want_count INTEGER DEFAULT 0,                      -- 想要人数
    view_count INTEGER DEFAULT 0,                      -- 浏览量
    condition_name VARCHAR(100),                       -- 商品成色
    location VARCHAR(200),                             -- 发货地
    seller_credit VARCHAR(100),                        -- 卖家信用
    category VARCHAR(100),                             -- 商品类目
    source_url TEXT,                                   -- 来源链接
    source_type VARCHAR(50),                           -- 来源类型(keyword/store)
    status TINYINT DEFAULT 0,                          -- 状态 0-待分析 1-已分析 2-已发布
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),
    updated_time DATETIME DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_opportunity_product_category ON opportunity_product(category);
CREATE INDEX IF NOT EXISTS idx_opportunity_product_status ON opportunity_product(status);
CREATE INDEX IF NOT EXISTS idx_opportunity_product_created_time ON opportunity_product(created_time);

CREATE TRIGGER IF NOT EXISTS update_opportunity_product_time
AFTER UPDATE ON opportunity_product
BEGIN
    UPDATE opportunity_product SET updated_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;

-- 商机发现模块 - 商品分析表
CREATE TABLE IF NOT EXISTS opportunity_analysis (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    product_id INTEGER NOT NULL,                       -- 关联商机商品ID
    ai_summary TEXT,                                   -- AI分析摘要
    avg_price DECIMAL(10,2),                           -- 市场均价
    min_price DECIMAL(10,2),                           -- 最低价
    max_price DECIMAL(10,2),                           -- 最高价
    active_count INTEGER DEFAULT 0,                    -- 在售数量
    demand_heat INTEGER DEFAULT 0,                     -- 需求热度
    hot_points TEXT,                                   -- 热点分析(JSON)
    rewritten_title VARCHAR(500),                      -- AI改写标题
    rewritten_desc TEXT,                               -- AI改写描述
    recommended_price DECIMAL(10,2),                   -- 建议定价
    estimated_profit_rate DECIMAL(5,2),                -- 预估利润率(%)
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (product_id) REFERENCES opportunity_product(id)
);

CREATE INDEX IF NOT EXISTS idx_opportunity_analysis_product_id ON opportunity_analysis(product_id);

-- 商机发现模块 - 趋势数据表
CREATE TABLE IF NOT EXISTS opportunity_trend (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    keyword VARCHAR(200) NOT NULL,
    heat INTEGER DEFAULT 0,
    created_time DATETIME DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_opportunity_trend_keyword ON opportunity_trend(keyword);

-- 发布日志表
CREATE TABLE IF NOT EXISTS publish_log (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    account_id INTEGER NOT NULL,                           -- 发布账号ID
    title VARCHAR(500),                                    -- 商品标题
    description TEXT,                                      -- 商品描述
    price VARCHAR(20),                                     -- 价格
    status VARCHAR(20) DEFAULT 'pending',                  -- 状态: pending/publishing/success/failed
    item_url VARCHAR(500),                                 -- 发布成功后的商品链接
    item_id VARCHAR(64),                                   -- 发布成功后的商品ID
    error_message TEXT,                                    -- 失败原因
    resolved_address VARCHAR(200),                         -- 实际使用的地址
    screenshot TEXT,                                       -- 失败时的截图（base64）
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),
    updated_time DATETIME DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_publish_log_account_id ON publish_log(account_id);
CREATE INDEX IF NOT EXISTS idx_publish_log_status ON publish_log(status);
CREATE INDEX IF NOT EXISTS idx_publish_log_created_time ON publish_log(created_time);

CREATE TRIGGER IF NOT EXISTS update_publish_log_time
AFTER UPDATE ON publish_log
BEGIN
    UPDATE publish_log SET updated_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;

-- 发布地址池表
CREATE TABLE IF NOT EXISTS publish_address (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name VARCHAR(120) NOT NULL,                            -- 地址名称
    search_keyword VARCHAR(200) NOT NULL,                  -- 搜索关键词（用于Playwright搜索）
    account_id INTEGER,                                    -- 账号范围（null=全局）
    weight INTEGER DEFAULT 1,                              -- 随机权重（默认1）
    sort_order INTEGER DEFAULT 100,                        -- 排序
    is_enabled BOOLEAN DEFAULT 1,                          -- 是否启用
    use_count INTEGER DEFAULT 0,                           -- 使用次数
    last_used_at DATETIME,                                 -- 最后使用时间
    remark VARCHAR(500),                                   -- 备注
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),
    updated_time DATETIME DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_publish_address_account_id ON publish_address(account_id);
CREATE INDEX IF NOT EXISTS idx_publish_address_is_enabled ON publish_address(is_enabled);

CREATE TRIGGER IF NOT EXISTS update_publish_address_time
AFTER UPDATE ON publish_address
BEGIN
    UPDATE publish_address SET updated_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;


-- 快捷短语表
CREATE TABLE IF NOT EXISTS xianyu_quick_phrase (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    account_id INTEGER NOT NULL,
    content TEXT NOT NULL,
    category VARCHAR(50),
    sort_order INTEGER DEFAULT 0,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (account_id) REFERENCES xianyu_account(id)
);

-- 创建快捷短语表索引
CREATE INDEX IF NOT EXISTS idx_quick_phrase_account_id ON xianyu_quick_phrase(account_id);
CREATE INDEX IF NOT EXISTS idx_quick_phrase_category ON xianyu_quick_phrase(category);

-- 创建快捷短语表更新时间触发器
CREATE TRIGGER IF NOT EXISTS update_xianyu_quick_phrase_time
AFTER UPDATE ON xianyu_quick_phrase
BEGIN
    UPDATE xianyu_quick_phrase SET updated_at = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;

-- 评价记录表
CREATE TABLE IF NOT EXISTS xianyu_rate_record (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    account_id INTEGER NOT NULL,
    order_id VARCHAR(50) NOT NULL,
    buyer_user_id VARCHAR(50),
    s_id VARCHAR(100),
    content TEXT,
    status INTEGER DEFAULT 0, -- 0=pending, 1=sent, -1=fail
    error TEXT,
    sent_at DATETIME,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (account_id) REFERENCES xianyu_account(id)
);

-- 创建评价记录表索引
CREATE INDEX IF NOT EXISTS idx_rate_record_account_id ON xianyu_rate_record(account_id);
CREATE INDEX IF NOT EXISTS idx_rate_record_order_id ON xianyu_rate_record(order_id);
CREATE INDEX IF NOT EXISTS idx_rate_record_status ON xianyu_rate_record(status);

-- 通知渠道表
CREATE TABLE IF NOT EXISTS xianyu_notification_channel (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    type VARCHAR(20) NOT NULL, -- 'email', 'webhook'
    name VARCHAR(100) NOT NULL,
    config TEXT NOT NULL, -- JSON: SMTP配置或webhook URL
    enabled INTEGER DEFAULT 1,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME DEFAULT CURRENT_TIMESTAMP
);

-- 通知日志表
CREATE TABLE IF NOT EXISTS xianyu_notification_log (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    channel_id INTEGER,
    event_type VARCHAR(50) NOT NULL, -- 'ws_disconnect', 'cookie_expire', 'kami_low', 'delivery_fail', 'captcha', 'monitor_alert'
    title VARCHAR(200),
    content TEXT,
    status INTEGER DEFAULT 0, -- 0=pending, 1=sent, -1=fail, -2=未启用/抑制(事件未启用/无可用渠道/去重命中)
    error TEXT,
    context_key VARCHAR(100), -- 去重上下文键，如 'accountId:123'、'kamiConfigId:5'，可为空(全局事件)
    sent_at DATETIME,
    created_at DATETIME DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (channel_id) REFERENCES xianyu_notification_channel(id)
);

-- 创建通知渠道表索引
CREATE INDEX IF NOT EXISTS idx_notification_channel_type ON xianyu_notification_channel(type);
CREATE INDEX IF NOT EXISTS idx_notification_channel_enabled ON xianyu_notification_channel(enabled);

-- 创建通知日志表索引
CREATE INDEX IF NOT EXISTS idx_notification_log_channel_id ON xianyu_notification_log(channel_id);
CREATE INDEX IF NOT EXISTS idx_notification_log_event_type ON xianyu_notification_log(event_type);
CREATE INDEX IF NOT EXISTS idx_notification_log_status ON xianyu_notification_log(status);
CREATE INDEX IF NOT EXISTS idx_notification_log_created_at ON xianyu_notification_log(created_at);
CREATE INDEX IF NOT EXISTS idx_notification_log_context_key ON xianyu_notification_log(context_key);

-- 创建通知渠道表更新时间触发器
CREATE TRIGGER IF NOT EXISTS update_xianyu_notification_channel_time
AFTER UPDATE ON xianyu_notification_channel
BEGIN
    UPDATE xianyu_notification_channel SET updated_at = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;

-- 发布草稿表
CREATE TABLE IF NOT EXISTS xianyu_publish_draft (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    xianyu_account_id BIGINT NOT NULL,
    title VARCHAR(100),
    description TEXT,
    price DECIMAL(10,2),
    original_price DECIMAL(10,2),
    images TEXT,
    cover_image_index INTEGER DEFAULT 0,
    category_id VARCHAR(50),
    category_name VARCHAR(100),
    condition_id INTEGER,
    condition_name VARCHAR(50),
    brand VARCHAR(100),
    shipping_type INTEGER DEFAULT 1,
    address_keyword VARCHAR(200),
    address_name VARCHAR(200),
    address_snapshot TEXT,
    remark TEXT,
    spec_groups TEXT,
    status TINYINT DEFAULT 0,
    error_message TEXT,
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),
    updated_time DATETIME DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

CREATE INDEX IF NOT EXISTS idx_draft_account_id ON xianyu_publish_draft(xianyu_account_id);
CREATE INDEX IF NOT EXISTS idx_draft_status ON xianyu_publish_draft(status);
CREATE INDEX IF NOT EXISTS idx_draft_created_time ON xianyu_publish_draft(created_time);

CREATE TRIGGER IF NOT EXISTS update_xianyu_publish_draft_time
AFTER UPDATE ON xianyu_publish_draft
BEGIN
    UPDATE xianyu_publish_draft SET updated_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;

-- 商品监控 - 监控分类表
CREATE TABLE IF NOT EXISTS xianyu_monitor_category (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name VARCHAR(100) NOT NULL,
    sort_order INTEGER DEFAULT 0,
    created_at DATETIME DEFAULT (datetime('now', 'localtime')),
    updated_at DATETIME DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_monitor_category_name ON xianyu_monitor_category(name);

CREATE TRIGGER IF NOT EXISTS update_xianyu_monitor_category_time
AFTER UPDATE ON xianyu_monitor_category
BEGIN
    UPDATE xianyu_monitor_category SET updated_at = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;

-- 商品监控 - 监控任务表
CREATE TABLE IF NOT EXISTS xianyu_monitor_task (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    account_id INTEGER NOT NULL,
    keyword VARCHAR(200) NOT NULL,
    price_min DECIMAL(10,2),
    price_max DECIMAL(10,2),
    publish_days INTEGER,
    interval_minutes INTEGER DEFAULT 30,
    enabled INTEGER DEFAULT 1,
    category_id INTEGER,
    fallback_account_id INTEGER,
    use_proxy INTEGER DEFAULT 0,
    proxy_url VARCHAR(500),
    filter_mode INTEGER NOT NULL DEFAULT 1,
    filter_price_min DECIMAL(10,2),
    filter_price_max DECIMAL(10,2),
    filter_keywords_include VARCHAR(500),
    filter_keywords_exclude VARCHAR(500),
    filter_min_seller_credit INTEGER,
    filter_location_pref VARCHAR(200),
    ai_filter_prompt TEXT,
    notify_enabled INTEGER DEFAULT 0,
    notify_on_new INTEGER DEFAULT 1,
    notify_on_price_drop INTEGER DEFAULT 1,
    notify_channel_ids VARCHAR(500),
    last_run_at DATETIME,
    last_error TEXT,
    created_at DATETIME DEFAULT (datetime('now', 'localtime')),
    updated_at DATETIME DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (category_id) REFERENCES xianyu_monitor_category(id)
);

CREATE INDEX IF NOT EXISTS idx_monitor_task_enabled ON xianyu_monitor_task(enabled);
CREATE INDEX IF NOT EXISTS idx_monitor_task_category ON xianyu_monitor_task(category_id);
CREATE INDEX IF NOT EXISTS idx_monitor_task_account ON xianyu_monitor_task(account_id);

CREATE TRIGGER IF NOT EXISTS update_xianyu_monitor_task_time
AFTER UPDATE ON xianyu_monitor_task
BEGIN
    UPDATE xianyu_monitor_task SET updated_at = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;

-- 商品监控 - 监控商品表
CREATE TABLE IF NOT EXISTS xianyu_monitor_item (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    task_id INTEGER NOT NULL,
    item_id VARCHAR(50) NOT NULL,
    title VARCHAR(500),
    price DECIMAL(10,2),
    last_price DECIMAL(10,2),
    price_changed INTEGER DEFAULT 0,
    seller_id VARCHAR(50),
    seller_name VARCHAR(200),
    seller_credit INTEGER,
    image_url VARCHAR(1000),
    item_url VARCHAR(1000),
    publish_time DATETIME,
    first_seen_at DATETIME DEFAULT (datetime('now', 'localtime')),
    last_seen_at DATETIME DEFAULT (datetime('now', 'localtime')),
    processed INTEGER DEFAULT 0,
    filter_passed INTEGER,
    ai_filter_cached INTEGER DEFAULT 0,
    FOREIGN KEY (task_id) REFERENCES xianyu_monitor_task(id)
);

CREATE INDEX IF NOT EXISTS idx_monitor_item_task ON xianyu_monitor_item(task_id);
CREATE INDEX IF NOT EXISTS idx_monitor_item_id ON xianyu_monitor_item(item_id);
CREATE INDEX IF NOT EXISTS idx_monitor_item_processed ON xianyu_monitor_item(processed);
CREATE INDEX IF NOT EXISTS idx_monitor_item_price_changed ON xianyu_monitor_item(price_changed);
CREATE UNIQUE INDEX IF NOT EXISTS idx_monitor_item_task_item ON xianyu_monitor_item(task_id, item_id);

-- 商品监控 - 价格历史表
CREATE TABLE IF NOT EXISTS xianyu_monitor_price_history (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    item_id VARCHAR(50) NOT NULL,
    task_id INTEGER NOT NULL,
    old_price DECIMAL(10,2),
    new_price DECIMAL(10,2),
    recorded_at DATETIME DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (task_id) REFERENCES xianyu_monitor_task(id)
);

CREATE INDEX IF NOT EXISTS idx_price_history_item ON xianyu_monitor_price_history(item_id);
CREATE INDEX IF NOT EXISTS idx_price_history_task ON xianyu_monitor_price_history(task_id);
CREATE INDEX IF NOT EXISTS idx_price_history_time ON xianyu_monitor_price_history(recorded_at);

-- 商品监控 - 筛选日志表
CREATE TABLE IF NOT EXISTS xianyu_monitor_filter_log (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    task_id INTEGER NOT NULL,
    item_id VARCHAR(50),
    item_title VARCHAR(500),
    filter_mode INTEGER NOT NULL,
    passed INTEGER NOT NULL,
    reason TEXT,
    notified INTEGER DEFAULT 0,
    created_at DATETIME DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (task_id) REFERENCES xianyu_monitor_task(id)
);

CREATE INDEX IF NOT EXISTS idx_filter_log_task ON xianyu_monitor_filter_log(task_id);
CREATE INDEX IF NOT EXISTS idx_filter_log_passed ON xianyu_monitor_filter_log(passed);
CREATE INDEX IF NOT EXISTS idx_filter_log_item ON xianyu_monitor_filter_log(item_id);

-- 商品监控 - 采集执行日志表
CREATE TABLE IF NOT EXISTS xianyu_monitor_execution_log (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    task_id INTEGER NOT NULL,
    account_id INTEGER,
    status VARCHAR(20) NOT NULL,
    items_found INTEGER DEFAULT 0,
    items_new INTEGER DEFAULT 0,
    items_updated INTEGER DEFAULT 0,
    duration_ms INTEGER,
    error TEXT,
    started_at DATETIME,
    finished_at DATETIME,
    created_at DATETIME DEFAULT (datetime('now', 'localtime')),
    FOREIGN KEY (task_id) REFERENCES xianyu_monitor_task(id)
);

CREATE INDEX IF NOT EXISTS idx_exec_log_task ON xianyu_monitor_execution_log(task_id);
CREATE INDEX IF NOT EXISTS idx_exec_log_status ON xianyu_monitor_execution_log(status);
CREATE INDEX IF NOT EXISTS idx_exec_log_finished ON xianyu_monitor_execution_log(finished_at);

-- 异步任务管理
CREATE TABLE IF NOT EXISTS async_task (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    task_id VARCHAR(64) NOT NULL UNIQUE,
    task_type VARCHAR(32) NOT NULL,
    task_name VARCHAR(200),
    account_id BIGINT,
    total INTEGER DEFAULT 0,
    success_count INTEGER DEFAULT 0,
    failed_count INTEGER DEFAULT 0,
    pending_count INTEGER DEFAULT 0,
    status VARCHAR(16) NOT NULL DEFAULT 'pending',
    result_data TEXT,
    error_message TEXT,
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),
    updated_time DATETIME DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_async_task_id ON async_task(task_id);
CREATE INDEX IF NOT EXISTS idx_async_task_type ON async_task(task_type);
CREATE INDEX IF NOT EXISTS idx_async_task_status ON async_task(status);
CREATE INDEX IF NOT EXISTS idx_async_task_account ON async_task(account_id);
CREATE INDEX IF NOT EXISTS idx_async_task_created ON async_task(created_time);

CREATE TRIGGER IF NOT EXISTS update_async_task_time
AFTER UPDATE ON async_task
BEGIN
    UPDATE async_task SET updated_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;

-- SMTP 全局配置表（支持多条记录）
CREATE TABLE IF NOT EXISTS xianyu_notification_smtp_config (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    name VARCHAR(100) NOT NULL,                -- SMTP 配置名称（如"QQ企业邮"）
    description VARCHAR(500),                  -- 备注说明
    host VARCHAR(200) NOT NULL,                -- SMTP 服务器地址
    port INTEGER NOT NULL DEFAULT 465,         -- SMTP 端口
    username VARCHAR(200) NOT NULL,            -- SMTP 登录用户名（发件人邮箱）
    password VARCHAR(500) NOT NULL,            -- SMTP 登录密码/授权码
    from_addr VARCHAR(200) NOT NULL,           -- 发件人邮箱地址
    ssl_enabled INTEGER DEFAULT 1,             -- 是否启用 SSL: 0=关闭, 1=启用
    created_at DATETIME DEFAULT (datetime('now', 'localtime')),
    updated_at DATETIME DEFAULT (datetime('now', 'localtime'))
);

-- 事件通知配置表
CREATE TABLE IF NOT EXISTS xianyu_notification_event_config (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    event_type VARCHAR(50) NOT NULL UNIQUE,
    enabled INTEGER DEFAULT 1,
    channel_ids VARCHAR(500),
    created_at DATETIME DEFAULT (datetime('now', 'localtime')),
    updated_at DATETIME DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_event_config_type ON xianyu_notification_event_config(event_type);

CREATE TRIGGER IF NOT EXISTS update_xianyu_notification_smtp_config_time
AFTER UPDATE ON xianyu_notification_smtp_config
BEGIN
    UPDATE xianyu_notification_smtp_config SET updated_at = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;

CREATE TRIGGER IF NOT EXISTS update_xianyu_notification_event_config_time
AFTER UPDATE ON xianyu_notification_event_config
BEGIN
    UPDATE xianyu_notification_event_config SET updated_at = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;
