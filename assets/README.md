# assets · 成员 C 成品图索引

所有 PNG 均为白底高清图，可直接由成员 D 插入 Word。截图来自 `prototype` 前端与契约演示后端的真实联调；模型图由 PlantUML + Graphviz 导出。

## 1 系统运行实测截图（1920×1080）

| 文件 | 场景 | 建议图注 |
|---|---|---|
| `fig-ui-01-create-order.png` | 居民新建预约 | 图 5-1 居民新建预约页：服务区强制下拉、时段容量、高风险与低风险品类 |
| `fig-ui-02-risk-gate-blocked.png` | 回收员揽收被后端 409 拦截；左侧页面告警 + 右侧 Edge F12 Network 响应 | 图 5-2 高风险门禁拦截：`POST .../collect` 返回 409 `RISK_GATE_BLOCKED`（F12 Network 证据） |
| `fig-ui-03a-risk-ack.png` | 高风险含数据设备告知与确认方式（v1.0） | 图 5-3a 高风险设备告知与两种风险确认方式 |
| `fig-ui-03b-collect-success.png` | 完成风险确认后揽收成功 | 图 5-3b 风险确认后回收员揽收成功，状态进入 `Collected` |
| `fig-ui-04-custody-timeline.png` | Certified 后完整 8 条监管链事件 | 图 5-4 订单监管链时间线（8 条只追加事件） |
| `fig-ui-05-certificate.png` | 导出的 HTML 凭证预览与 BR-10 声明 | 图 5-5 回收凭证：脱敏信息、品类、监管链、风险确认摘要与 BR-10 教学演示声明 |

> 按成员 C 执行手册允许的方案，`fig-ui-03` 拆为 `03a` / `03b` 两张。`fig-ui-02` 为真实 Edge DevTools（F12 → Network）抓屏，含浏览器地址栏/系统任务栏；其余为页面内容截图。

## 2 UML / ER / 部署图

| 文件 | 尺寸（px） | 内容 |
|---|---|---|
| `fig-uml-01-usecase.png` | 2178×2616 | 5 类执行者、UC02–UC11、UC06 include UC07、UC10 include UC04；UC01 登录认证作为公共前置标注 |
| `fig-uml-02-state.png` | 1844×2736 | 10 状态、16 条合法迁移、5 条进入 Exception 的边，无 Created |
| `fig-uml-03-class.png` | 3775×1716 | 核心领域类图；已删除 CollectApp → RiskGate，门禁由 OrderFSM 调用 |
| `fig-uml-04-seq-collect.png` | 2406×2076 | 交接确认 + 高风险揽收成功时序；CollectApp → OrderFSM → RiskGate |
| `fig-uml-05-seq-blocked.png` | 2395×1915 | 门禁阻断时序；NEED_RESIDENT_CONFIRM 与 RISK_GATE_BLOCKED |
| `fig-uml-06-er.png` | 2490×1846 | 10 个实体与基数关系，含只追加约束说明 |
| `fig-uml-07-deploy.png` | 2146×789 | 浏览器 → 分层单体:8080 → MySQL 8 + 凭证文件存储 |

PlantUML 源文件位于 `assets/diagrams/source/`。重新导出（需 Java、Graphviz `dot`、PlantUML jar）：

```powershell
$env:GRAPHVIZ_DOT = 'C:\Program Files\Graphviz\bin\dot.exe'
java -jar plantuml.jar -tpng -charset UTF-8 -o assets assets/diagrams/source/*.puml
```

## 3 说明

- 用例图为了可读性省略了 UC01 到各执行者的连线，并在图标题中说明「UC01 登录认证为公共前置」；5 类执行者和 UC02–UC11 均清晰可见。
- `fig-ui-02` 中 409 响应体为真实 `{ "code": "RISK_GATE_BLOCKED", "message": "...", "orderId": "E202612180001" }`。
- 演示后端与前端源码在 `prototype/`；操作与联调说明见项目根目录 `12A-成员C-前端实现与演示操作说明.md`。
