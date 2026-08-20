# AGENTS.md

本仓库是闲鱼自动化管理系统：根目录是 Spring Boot 后端，`vue-code/` 是独立的 Vue/Vite 前端。

## 代码边界

- 后端入口为 `src/main/java/com/feijimiao/xianyuassistant/XianYuAssistantApplication.java`；REST 控制器、业务服务、MyBatis Mapper、配置、WebSocket 分别位于 `controller/`、`service/`、`mapper/`、`config/`、`websocket/`。
- 前端入口为 `vue-code/src/main.ts`；路由在 `src/router/`，请求封装在 `src/api/`，页面在 `src/views/`。
- `src/main/resources/static/` 是 Vite 构建产物，构建时会清空目录；修改前端源码，不要手改其中的产物。
- 前端依赖和锁文件只认 `vue-code/package.json`、`vue-code/package-lock.json`；根目录 `package-lock.json` 为空壳，不要在根目录运行 npm。
- `util/` 与 `utils/` 两个 Java 包同时存在；新增工具前先确认所属包，消息解密相关代码在 `utils/MessageDecryptUtils`。

## 开发与验证命令

前端命令在 `vue-code/` 执行：

```bash
npm ci
npm run dev
npm run type-check
npm run lint
npm run build
npm run build:spring
```

- `npm run dev` 使用 5173 端口，`/api`、`/ai`、`/uploads` 代理到后端 12400 端口。
- `npm run build` 会并行执行类型检查和 Vite 构建；`npm run build:spring` 只执行 Vite 构建并输出到 `../src/main/resources/static/`，Docker 和 `start-dev.sh` 使用后者。
- `npm run lint` 的脚本包含 `eslint . --fix --cache`，运行后必须检查工作区是否出现自动修复。
- 前端 `package.json` 没有测试脚本；不要臆造 Vitest/Cypress 命令。

后端在仓库根目录执行；PowerShell 使用 `mvnw.cmd`，POSIX Shell 使用 `./mvnw`：

```text
mvnw.cmd spring-boot:run
mvnw.cmd test
mvnw.cmd test -Dtest=WebSocketMessageRouterTest
mvnw.cmd clean package -DskipTests
```

发布 JAR 时必须先构建前端，再运行 Maven；`pom.xml` 不会自动调用 npm。Docker 构建已在 `Dockerfile` 中按此前端、后端顺序执行。部署脚本 `deploy.sh` 会执行 Docker Compose 构建、启动和健康检查。

## 运行时与配置

- `pom.xml` 和 Dockerfile 的真实 Java 版本是 17；`vue-code/package.json` 要求 Node `^20.19.0 || >=22.12.0`。README 中的 Java 21、旧端口 8080 等文案不作为命令依据。
- 默认服务端口是 12400。开发时需先启动 Spring Boot，再启动 Vite；生产构建后的前端由 Spring Boot 从 `static/` 提供。
- 本地 SQLite 默认在 `${user.home}/xianyu_assistant.db`；Docker 通过 `SPRING_DATASOURCE_URL` 使用 `/app/dbdata/xianyu_assistant.db`，Compose 持久化 `dbdata/`、`logs/`、`uploads/`。
- POI 接口需要部署地点坐标，使用 `XIANYU_POI_LONGITUDE` 和 `XIANYU_POI_LATITUDE` 覆盖默认值（仓库内仅为公开示例坐标）；服务端不读取浏览器定位。
- JWT 使用环境变量 `JWT_SECRET`（≥32 字符）。未配置时 `JwtUtil` 启动会生成临时密钥并打警告，重启后已签发 Token 失效；不要把固定密钥写回仓库。
- AI 的 `ai_api_key`、`ai_base_url`、`ai_model` 从 `xianyu_sys_setting` 动态读取并可热更新；不要把 API Key 写入 `application.yaml` 或日志。主类已排除 Spring AI OpenAI 自动配置，AI 客户端由 `config/rag/` 自行管理，缺少 Key 时应保持降级。
- 开源/换仓：不要提交 `.env`、`*.har`、`dbdata/`、`logs/`、`uploads/`、`*.db`；可用 `scripts/export-clean-opensource.sh` 做无历史干净导出。
- Docker 运行时使用 Playwright 镜像；涉及扫码登录或浏览器保活时不要假设普通 JDK 镜像已安装浏览器。

## 数据库与业务约束

- `src/main/resources/sql/schema.sql` 是常规 schema 的源文件。应用启动后的 `DatabaseInitListener` 会自动补齐缺失的表、列、索引和触发器；新增结构先改该文件。删除表或其他破坏性迁移不会由这套补齐逻辑自动完成，先检查 `src/main/resources/sql/` 的现有脚本和说明。
- MyBatis-Plus 使用 `EnumOrdinalTypeHandler` 按序号持久化枚举；新增枚举值只能追加，不能调整既有顺序。
- WebSocket 收到消息后经解密、解析并发布 `ChatMessageReceivedEvent`，再由多个 `@Async` 监听器处理保存、自动发货等副作用。新增消息业务优先增加事件监听器，不要阻塞 WebSocket 接收线程；监听器执行顺序不保证。
- Cookie、`_m_h5_tk`、WebSocket Token 的刷新间隔包含随机抖动，用于降低风控；修改保活或重连逻辑时不要改成固定间隔。

## 测试约定

- 后端测试使用 JUnit 5 和 Mockito；多数测试直接实例化实现类并 mock 依赖，不启动完整 Spring 上下文。
- 私有依赖注入和内部状态测试沿用 `ReflectionTestUtils.setField`/`invokeMethod`，参考 `CredentialRefreshRegressionTest` 和 `BatchPublishServiceTest`。
- Lombok 依赖 Maven 注解处理器；IDE 中 Java 编译异常时先确认已启用 annotation processing。

<!-- CODEGRAPH_START -->
## CodeGraph

In repositories indexed by CodeGraph (a `.codegraph/` directory exists at the repo root), reach for it BEFORE grep/find or reading files when you need to understand or locate code:

- **MCP tool** (when available): `codegraph_explore` answers most code questions in one call — the relevant symbols' verbatim source plus the call paths between them, including dynamic-dispatch hops grep can't follow. Name a file or symbol in the query to read its current line-numbered source. If it's listed but deferred, load it by name via tool search.
- **Shell** (always works): `codegraph explore "<symbol names or question>"` prints the same output.

If there is no `.codegraph/` directory, skip CodeGraph entirely — indexing is the user's decision.
<!-- CODEGRAPH_END -->
