# ETrace 原型（成员 C 交付）

> Vue 3 + TypeScript + Vite + Element Plus + Pinia + Vue Router + Axios 全角色前端，配套一个**与接口契约一致的 Node 演示后端**，用于无 B 后端时完成 C 的前端联调、6 步主路径验证与截图。
>
> 最终后端仍以成员 B 的 Spring Boot 实现为准；前端通过 `/api` 契约对接，替换后端无需改页面。

## 目录

```text
prototype/
├─ package.json                 # 根脚本：dev / demo / build / capture / verify
├─ start-demo.bat               # Windows 双击：安装依赖 → 构建 → 启动
├─ frontend/                    # Vue 3 + TS + Element Plus
│  └─ src/
│     ├─ views/resident/        # W1 新建预约、我的订单（W2/W4/W5 入口）
│     ├─ views/collector/       # W3 今日任务、拒收
│     ├─ views/station/         # 入库、批次出站
│     ├─ views/recycler/        # Mock 接收
│     ├─ views/admin/           # 派单、异常处置、基础配置
│     ├─ views/OrderDetailView.vue
│     ├─ views/CertificateView.vue
│     ├─ components/            # 品牌头、统一错误横幅、风险告知弹窗、状态芯片
│     ├─ stores/                # auth / meta / ui
│     ├─ api/                   # Axios 实例与拦截器、契约 API
│     └─ styles/base.css
├─ mock-server/                 # 契约演示后端（Node + Express，内存数据）
│  └─ src/
│     ├─ domain/orderFsm.js     # 16 条合法迁移
│     ├─ domain/riskGate.js     # 只校验 RISK_ACKNOWLEDGEMENT
│     ├─ certificate.js         # HTML 凭证（含 BR-10）
│     └─ store.js/services.js
└─ scripts/
   ├─ demo-api.mjs              # 重置/造数辅助
   └─ capture-screenshots.mjs   # 自动走 6 步并截图到 ../assets
```

## 快速启动

环境：Windows/Linux/macOS，Node.js 20+（实测 Node 24）、现代 Chrome/Edge。

```bash
cd prototype
npm install
npm run demo
```

- 打开 <http://127.0.0.1:8080>。
- 开发：`npm run dev`（Vite `http://127.0.0.1:5173`，代理 `/api` 到 `8080`）。
- 回归测试、类型检查和生产构建：`npm run verify`。
- 浏览器复测：启动演示服务后，在另一个终端执行 `npm run capture -- --check`。它会重置演示数据并验证门禁、凭证和监管链。加上 `--mobile` 可在 390 px 视口复测。直接执行 `npm run capture` 会重新生成桌面截图。需本机 Edge，可用 `EDGE_PATH` 指定浏览器路径。含 DevTools 的 `fig-ui-02` 仍需手动采集。
- 演示数据在内存中，重启后端即重置；管理员可调用 `POST /api/demo/reset`。

Windows 用户可直接双击 `start-demo.bat`。

### 演示账号

密码均为 `123456`：

| 账号 | 角色 | 用途 |
|---|---|---|
| `resident1` | RESIDENT | 下单、交接确认、风险确认、时间线、凭证 |
| `resident2` | RESIDENT | 越权测试（访问他人订单应 403） |
| `collector1` | COLLECTOR | 核验、门禁拦截、揽收、拒收 |
| `station1` | STATION | 入库、批次出站 |
| `recycler1` | RECYCLER | 处置方 Mock 接收 |
| `admin1` | ADMIN | 派单、异常挂起/恢复/终止、品类与时段配置 |

## 前端实现要点

- **页面/权限**：路由守卫按 `RESIDENT / COLLECTOR / STATION / RECYCLER / ADMIN` 管控；顶部导航按角色动态显示菜单；登录页/顶部「切换角色」均可一键填入演示账号。
- **错误契约**：Axios 响应拦截器统一读取 `code` / `message` / `orderId`，`ErrorBanner` 始终展示 HTTP 状态码、完整错误码、消息、方法与路径；`403`/`409` 不会只在控制台出现。
- **高风险门禁**：W3 的「揽收完成」按钮**不禁用**；携带 `residentConfirmedAt` 与 `RiskAcknowledgement` 的校验全部在后端 `CollectApp → OrderFSM → RiskGate` 链中执行。
- **状态机**：前端不出现 `Created`；全部状态标签、操作按钮与 API 的八/九个错误码对齐。
- **隐私**：订单列表、详情、凭证均显示脱敏手机号。
- **凭证**：`W5` 不再二次拼装业务数据，直接渲染后端返回的 HTML 并调用 `iframe.contentWindow.print()`；BR-10 声明位于凭证页脚红框。
- **类型**：`src/types.ts` 与 DTO/状态/错误契约同构；`vue-tsc -b` 通过。
- **字体与交互**：界面采用 Inter 和 Geist Mono，中文优先使用系统字体，应用随附 Noto Sans SC 作为后备。参见 [字体授权](frontend/public/font-licenses.txt)。筛选与监管链参考 [ReUI](https://reui.io/blocks/data-grid/filtering)，风险告知弹窗采用 [Transitions.dev](https://transitions.dev/library.html) 的开合节奏。

## 演示后端约定

`mock-server` 是 C 的联调替身，不是成员 B 的正式 Spring Boot 实现。它按 `00-全员总控` §4/§5 返回：

- `POST /api/auth/login`、`GET /api/meta/init`
- `GET/POST /api/orders`、`GET /api/orders/{id}`
- `assign`、`risk-ack`、`confirm-handover`、`collect`、`reject`
- `station/check-in`、`station/outbound`、`recycler/receive`
- `POST/GET /api/orders/{id}/certificate`
- `exception`、`exception/resolve`
- 稳定错误码：`OUT_OF_ZONE`、`SLOT_FULL`、`FORBIDDEN_CATEGORY`、`ILLEGAL_TRANSITION`、`RISK_GATE_BLOCKED`、`NEED_RESIDENT_CONFIRM`、`FORBIDDEN`、`NOT_FOUND`（表单校验另返回 `VALIDATION_ERROR`）

**契约补充（需 B 确认）**：

- `GET /api/users?role=COLLECTOR`：管理员派单的下拉数据；前端在 404 时回退到预置账号。
- `PATCH /api/admin/categories/{id}`：修改品类风险等级/启用状态。
- `PATCH /api/admin/slots/{id}`：修改时段容量。
- 凭证接口返回 `{ orderId, orderNo, certNo, issuedAt, html }`；如 B 的返回结构不同，只需改 `CertificateView.vue`。

## 模型图

成品在 `../assets/fig-uml-*.png`，源文件在 `../assets/diagrams/source/*.puml`。在 `prototype/` 下重新导出需 Java、PlantUML jar 和 Graphviz。若 Java 无法找到 Graphviz，可设置 `GRAPHVIZ_DOT`。

```powershell
$env:PLANTUML_JAR = 'C:\tools\plantuml.jar'
npm run diagrams
```

可用 `npm run diagrams -- <输出目录>` 导出到其他目录。

## 已知边界

- 本交付包聚焦 C 的前端与演示后端；仓库 `dev` 分支另有 Java 后端。正式评分/提交前请把前端指向 B 的 Spring Boot 后端，并重新走一遍 6 步、必要时重截 `assets/fig-ui-*.png`。
- 凭证只生成 HTML，不内置 PDF 引擎；按 `03` §13 作为演进扩展。
- 演示后端是内存存储，重启后订单与容量恢复初始；这是为了让 D 反复验收/截图方便，不追求生产持久化。
