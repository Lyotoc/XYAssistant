-- 发布草稿表
CREATE TABLE IF NOT EXISTS xianyu_publish_draft (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    xianyu_account_id BIGINT NOT NULL,           -- 关联闲鱼账号ID
    
    -- 商品基本信息
    title VARCHAR(100),                          -- 商品标题（闲鱼限制30字）
    description TEXT,                            -- 商品描述
    price DECIMAL(10,2),                         -- 售价（元）
    original_price DECIMAL(10,2),                -- 原价（划线价，可选）
    
    -- 图片信息
    images TEXT,                                 -- 图片列表JSON
    cover_image_index INTEGER DEFAULT 0,         -- 封面图片索引
    
    -- 分类与属性
    category_id VARCHAR(50),                     -- 分类ID
    category_name VARCHAR(100),                  -- 分类名称
    condition_id INTEGER,                        -- 成色ID: 1=全新, 2=99新, 3=95新, 4=9成新, 5=8成新
    condition_name VARCHAR(50),                  -- 成色名称
    brand VARCHAR(100),                          -- 品牌（可选）
    
    -- 物流与地址
    shipping_type INTEGER DEFAULT 1,             -- 运费类型: 1=包邮, 2=自付
    address_keyword VARCHAR(200),                -- 地址搜索关键词
    address_name VARCHAR(200),                   -- 地址名称
    address_snapshot TEXT,                       -- 完整闲鱼POI快照JSON
    
    -- 其他
    remark TEXT,                                 -- 备注（可选）
    spec_groups TEXT,                            -- 商品规格组JSON（最多两组）
    status TINYINT DEFAULT 0,                    -- 状态: 0=草稿, 1=发布中, 2=已发布, 3=发布失败
    error_message TEXT,                          -- 最近一次发布失败原因
    
    -- 时间
    created_time DATETIME DEFAULT (datetime('now', 'localtime')),
    updated_time DATETIME DEFAULT (datetime('now', 'localtime')),
    
    FOREIGN KEY (xianyu_account_id) REFERENCES xianyu_account(id)
);

-- 索引
CREATE INDEX IF NOT EXISTS idx_draft_account_id ON xianyu_publish_draft(xianyu_account_id);
CREATE INDEX IF NOT EXISTS idx_draft_status ON xianyu_publish_draft(status);
CREATE INDEX IF NOT EXISTS idx_draft_created_time ON xianyu_publish_draft(created_time);

-- 更新时间触发器
CREATE TRIGGER IF NOT EXISTS update_xianyu_publish_draft_time
AFTER UPDATE ON xianyu_publish_draft
BEGIN
    UPDATE xianyu_publish_draft SET updated_time = CURRENT_TIMESTAMP WHERE id = NEW.id;
END;
