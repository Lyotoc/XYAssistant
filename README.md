# 闲鱼自动化管理系统

<div align="center">

![License](https://img.shields.io/badge/license-Apache%202.0-blue.svg)
![Java](https://img.shields.io/badge/Java-17-orange.svg)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-brightgreen.svg)
![Vue](https://img.shields.io/badge/Vue-3.5-green.svg)
![Version](https://img.shields.io/badge/version-2.0.4-blue.svg)

自托管的闲鱼店铺助手：多账号连接、消息与订单自动化、商品发布/监控、商机发现与 AI 回复。

[功能特性](#功能特性) • [界面预览](#界面预览) • [快速开始](#快速开始) • [使用指南](#使用指南) • [配置说明](#配置说明) • [技术栈](#技术栈) • [常见问题](#常见问题) • [安全须知](#安全须知)

</div>

---

## 功能特性

### 核心

| 功能 | 说明 |
|------|------|
| 数据面板 | 订单、发货、AI 回复与销售额趋势一览 |
| 闲鱼账号 | 扫码 / 手动添加，统一管理 Cookie 与 Token |
| 连接管理 | WebSocket 长连接、凭证保活、滑块指引 |
| 商品管理 | 同步闲鱼商品、草稿发布、批量同步到其他账号 |
| 消息管理 | 会话列表、历史消息、快速回复与图片发送 |

### 增长与运营

| 功能 | 说明 |
|------|------|
| 商机发现 | 按关键词挖掘在售样本，辅助选品与跟卖分析 |
| 商品监控 | 盯盘任务、价格/状态变化与通知 |
| 卡密仓库 | 虚拟货源批量导入，对接自动发货 |
| 自动发货 | 付款后按规则发送文本 / 链接 / 卡密，可自动确认 |
| 自动回复 | 关键词精确 / 模糊 / 正则；可选 AI + RAG |
| 自动评价 | 交易完成后按模板评价 |

### 系统

| 功能 | 说明 |
|------|------|
| 通知管理 | 邮件等通道与开关 |
| 任务管理 | 后台异步任务进度 |
| 操作日志 | 关键操作留痕，便于排查 |
| 系统设置 | AI 模型、业务开关等（API Key 存数据库） |

### 能力亮点

- Cookie / `_m_h5_tk` / WebSocket Token **随机间隔**刷新，降低风控
- 扫码登录（Playwright）与手动凭证更新
- Spring AI 兼容接口（默认通义兼容模式），缺 Key 自动降级
- 桌面 / 平板 / 手机响应式布局
- Docker Compose 一键部署，数据卷持久化

---

## 界面预览

> 截图来自当前运行中的 v2.0.4 界面；账号标识等敏感字段已打码。

### 登录

<div align="center">
  <img src="docs/images/00-login.png" alt="登录" width="720"/>
</div>

### 数据面板

<div align="center">
  <img src="docs/images/01-dashboard.png" alt="数据面板" width="900"/>
</div>

### 账号 · 连接 · 商品

<div align="center">
  <img src="docs/images/02-accounts.png" alt="闲鱼账号" width="45%"/>
  <img src="docs/images/03-connection.png" alt="连接管理" width="45%"/>
  <p><i>闲鱼账号 &nbsp;&nbsp;|&nbsp;&nbsp; 连接管理</i></p>
</div>

<div align="center">
  <img src="docs/images/04-goods.png" alt="商品管理" width="900"/>
  <p><i>商品管理（同步 / 上架 / 草稿）</i></p>
</div>

### 消息 · 商机 · 监控

<div align="center">
  <img src="docs/images/05-messages.png" alt="消息管理" width="45%"/>
  <img src="docs/images/06-opportunity.png" alt="商机发现" width="45%"/>
  <p><i>消息管理 &nbsp;&nbsp;|&nbsp;&nbsp; 商机发现</i></p>
</div>

<div align="center">
  <img src="docs/images/07-monitor.png" alt="商品监控" width="900"/>
  <p><i>商品监控</i></p>
</div>

### 自动化 · 设置

<div align="center">
  <img src="docs/images/08-auto-delivery.png" alt="自动发货" width="45%"/>
  <img src="docs/images/09-auto-reply.png" alt="自动回复" width="45%"/>
  <p><i>自动发货 &nbsp;&nbsp;|&nbsp;&nbsp; 自动回复</i></p>
</div>

<div align="center">
  <img src="docs/images/10-settings.png" alt="系统设置" width="900"/>
  <p><i>系统设置</i></p>
</div>

---

## 快速开始

### 方式一：Docker Compose（推荐）

**环境**: Docker 20.10+，Docker Compose v2

```bash
git clone <your-repo-url> XianYuAssistant
cd XianYuAssistant

# 可选：本地密钥与 POI 坐标
cp .env.example .env
# 编辑 .env，建议设置 JWT_SECRET（≥32 字符）和真实 POI 经纬度

# 构建并启动（也可用 ./deploy.sh）
docker compose up -d --build
```

浏览器访问：`http://localhost:12400`

**数据目录**（相对项目根目录）：

| 宿主机路径 | 容器路径 | 内容 |
|-----------|---------|------|
| `./dbdata` | `/app/dbdata` | SQLite、向量库等 |
| `./logs` | `/app/logs` | 运行日志 |
| `./uploads` | `/app/uploads` | 上传的商品图 |

```bash
# 常用命令
docker compose ps
docker compose logs -f xianyu-assistant
docker compose restart
docker compose down
```

### 方式二：本地开发

**环境**: JDK **17**、Node.js `^20.19 || >=22.12`、Maven Wrapper（自带）

```bash
# 终端 1：后端
./mvnw spring-boot:run

# 终端 2：前端（热更新，/api 代理到 12400）
cd vue-code
npm ci
npm run dev
```

- 前端开发服：`http://localhost:5173`
- 后端 API / 生产静态资源：`http://localhost:12400`

一键脚本（构建前端到 Spring `static/` 后启动）：

```bash
./start-dev.sh
```

### 方式三：打包 JAR

```bash
cd vue-code && npm ci && npm run build:spring && cd ..
./mvnw clean package -DskipTests
java -jar target/XianYuAssistant-2.0.4.jar
```

> `pom.xml` **不会**自动执行 npm，发布前必须先构建前端。

---

## 使用指南

### 首次流程

1. **打开系统** → 首次使用按页面提示注册管理员，之后使用账号密码登录  
2. **闲鱼账号** →「扫码添加」或「手动添加」Cookie  
3. **连接管理** → 选择账号 → 启动 WebSocket  
4. **商品管理** →「同步闲鱼商品」  
5. **自动发货 / 自动回复** → 按商品配置规则  

遇到滑块或连接失败时：

1. 浏览器打开 [闲鱼 IM](https://www.goofish.com/im) 完成验证  
2. 在连接管理中按「如何获取」更新 Cookie / Token  
3. 重新启动连接（避免频繁启停）

### 自动发货

付款且进入待发货后，按商品规则发送内容（文本、链接、卡密仓库等），可选自动确认发货。在「发货记录」查看结果与重试。

### 自动回复

为商品配置关键词规则（精确 / 模糊 / 正则）。可在系统设置配置 AI API Key 后启用智能回复与知识库。

### 商机发现与监控

- **商机发现**：输入关键词拉取真实在售样本，用于行情与选品  
- **商品监控**：创建盯盘任务，跟踪价格或状态变化并通知  

### 凭证刷新（简要）

| 凭证 | 作用 | 策略概要 |
|------|------|----------|
| Cookie | 登录态 | 定期 hasLogin 保活（带抖动） |
| `_m_h5_tk` | mtop 签名 | 周期性刷新 |
| WebSocket Token | 长连接鉴权 | 到期前刷新 |

具体间隔以实现代码与 `application.yaml` 中 `websocket.*`、`cookie-keep-alive.*` 为准。

---

## 配置说明

### 环境变量

参见 [`.env.example`](.env.example)：

| 变量 | 说明 |
|------|------|
| `JWT_SECRET` | 登录 JWT 签名密钥，**生产必填**，≥32 字符；不填则每次启动生成临时密钥 |
| `XIANYU_POI_LONGITUDE` / `XIANYU_POI_LATITUDE` | 发布地址 POI 查询坐标（服务端不读浏览器定位） |
| `SPRING_DATASOURCE_URL` | SQLite 路径（Compose 默认 `/app/dbdata/xianyu_assistant.db`） |
| `JAVA_OPTS` | JVM 参数，如 `-Xms256m -Xmx512m` |
| `SERVER_PORT` | 服务端口，默认 `12400` |

AI 的 `ai_api_key` / `ai_base_url` / `ai_model` 在 **系统设置** 中配置，写入数据库，支持热更新；不要写进仓库或日志。

### 默认端口

| 服务 | 端口 |
|------|------|
| Spring Boot | `12400` |
| Vite 开发服 | `5173` |

---

## 技术栈

### 后端

| 技术 | 版本（约） | 用途 |
|------|-----------|------|
| Java | 17 | 运行时 |
| Spring Boot | 3.5.x | 应用框架 |
| MyBatis-Plus | 3.5.x | ORM |
| SQLite | 3.42 | 嵌入式库 |
| Java-WebSocket / OkHttp | — | 长连接与 HTTP |
| Playwright | 1.40 | 扫码与浏览器保活 |
| Spring AI | — | OpenAI 兼容聊天 / Embedding |

### 前端

| 技术 | 版本（约） | 用途 |
|------|-----------|------|
| Vue | 3.5 | UI |
| TypeScript | 5.9 | 类型 |
| Vite | 7.x | 构建 |
| Element Plus | 2.x | 组件库 |
| Pinia / Vue Router / Axios | — | 状态、路由、请求 |

### 响应式

| 模式 | 宽度 | 导航 |
|------|------|------|
| 桌面 | > 1024px | 固定侧栏 |
| 平板 | 768–1024px | 可折叠侧栏 |
| 手机 | < 768px | 顶栏 + 抽屉 |

---

## 常见问题

**WebSocket 连不上？**  
检查 Cookie 是否有效；去闲鱼 IM 过滑块后手动更新凭证；减少频繁启停。

**如何更新 Cookie / Token？**  
连接管理页账号详情中的「如何获取」与手动更新入口。

**AI 无回复？**  
在系统设置填写可用的 API Key 与模型；未配置时功能会降级，不影响主流程。

**数据在哪？**  
Docker 默认 `dbdata/`、`logs/`、`uploads/`；本地开发 SQLite 默认在用户目录 `~/xianyu_assistant.db`（可用数据源 URL 覆盖）。

**Java 版本？**  
以 `pom.xml` 为准，当前为 **Java 17**（不要按过时文档中的 21 配置）。

---

## 安全须知

本项目会处理闲鱼 Cookie、WebSocket Token、AI Key、SMTP 密码等，**只应留在本机数据库或环境变量中**。

| 不要提交到 Git | 原因 |
|----------------|------|
| `.env` | 密钥与坐标（用 `.env.example` 作模板） |
| `*.har` 抓包 | 常含完整 Cookie |
| `*.db` / `dbdata/` / `logs/` / `uploads/` | 运行时隐私数据 |
| 未打码的后台截图 | 可能含账号、订单、聊天 |

**建议**：

1. 生产设置 `JWT_SECRET`  
2. 用真实部署地坐标覆盖 `XIANYU_POI_*`  
3. 换公开仓库时用无历史导出，避免旧提交残留：

```bash
./scripts/export-clean-opensource.sh /path/to/XianYuAssistant-oss --init-git
cd /path/to/XianYuAssistant-oss
git remote add origin <新仓库 URL>
git push -u origin main
```

---

## 目录结构（简）

```text
├── src/main/java/...     # Spring Boot 后端
├── src/main/resources/   # 配置、SQL、构建后的 static/
├── vue-code/             # Vue 3 前端源码
├── docs/images/          # README 截图
├── docker-compose.yml
├── Dockerfile
├── deploy.sh
├── start-dev.sh
└── scripts/export-clean-opensource.sh
```

---

## 贡献

欢迎 Issue / PR。提交前请：

- 不要包含真实 Cookie、Key、数据库或 HAR  
- 前端在 `vue-code/` 下开发与 lint  
- 后端测试：`./mvnw test`（可按需指定类）

参考（协议与实现可能不同）：[xianyu-auto-reply](https://github.com/zhinianboke/xianyu-auto-reply)

---

## 许可证

[Apache License 2.0](LICENSE)

---

## 免责声明

本项目仅供学习与技术交流。请遵守闲鱼平台规则与当地法律法规；使用本工具产生的任何后果由使用者自行承担。

---

<div align="center">

如果这个项目对你有帮助，欢迎 Star 支持。

</div>
