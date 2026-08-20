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

-- 插入一些初始趋势数据
CREATE TABLE IF NOT EXISTS opportunity_trend (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    keyword VARCHAR(200) NOT NULL,
    heat INTEGER DEFAULT 0,
    created_time DATETIME DEFAULT (datetime('now', 'localtime'))
);

CREATE INDEX IF NOT EXISTS idx_opportunity_trend_keyword ON opportunity_trend(keyword);
