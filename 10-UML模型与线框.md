# ETrace UML 模型与主路径线框

**版本：** V1.2（随基线锁定）  
**用途：** 补齐审稿 M2——用例图、状态图、类图、线框；导出 Word 时将 Mermaid 渲染为图片插入。

---

## 1 用例图（UML）

```mermaid
usecaseDiagram
  actor 居民 as R
  actor 回收员 as C
  actor 站点仓管 as S
  actor 管理员 as A
  actor 处置方 as P

  package ETrace {
    usecase UC02 as "UC02 创建回收预约单"
    usecase UC04 as "UC04 查看订单与监管链"
    usecase UC05 as "UC05 派单或接单"
    usecase UC06 as "UC06 上门核验与揽收"
    usecase UC07 as "UC07 高风险设备风险确认"
    usecase UC08 as "UC08 站点入库与出站"
    usecase UC09 as "UC09 处置方接收确认"
    usecase UC10 as "UC10 导出凭证"
    usecase UC11 as "UC11 拒收或异常处置"
  }

  R --> UC02
  R --> UC04
  R --> UC07
  R --> UC10
  C --> UC05
  C --> UC06
  C --> UC11
  A --> UC05
  A --> UC11
  S --> UC08
  P --> UC09
  UC06 ..> UC07 : include\n(当含HIGH明细)
  UC10 ..> UC04 : 读取时间线数据
```

---

## 2 订单状态图

```mermaid
stateDiagram-v2
  [*] --> Scheduled: 建单成功
  Scheduled --> Assigned: 派单/接单
  Scheduled --> Cancelled: 居民取消
  Assigned --> Collected: 揽收成功
  Assigned --> Rejected: 拒收
  Assigned --> Exception: 管理员挂起
  Collected --> AtStation: 入库
  AtStation --> Outbound: 出站
  Outbound --> ReceivedByRecycler: 处置接收
  ReceivedByRecycler --> Certified: 出具完成
  Exception --> Assigned: ADMIN恢复履约
  Exception --> Cancelled: ADMIN终止
  Cancelled --> [*]
  Rejected --> [*]
  Certified --> [*]
  note right of Exception
    Exception 非终态：
    仅 ADMIN 可恢复或终止
  end note
```

**V1.2 锁定：** 不使用 `Created` 状态；建单成功即 `Scheduled`，事件类型仍为 `ORDER_SCHEDULED`。

---

## 3 领域类图（核心）

```mermaid
classDiagram
  class PickupOrder {
    +OrderId id
    +OrderStatus status
    +ZoneId zoneId
    +LocalDate slotDate
    +String slotCode
    +String addressText
    +String phone
    +Instant residentConfirmedAt
  }
  class OrderItem {
    +CategoryId categoryId
    +int quantity
  }
  class Category {
    +String code
    +RiskLevel riskLevel
  }
  class RiskAcknowledgement {
    +AckMethod method
    +String textVersion
    +UserId by
    +Instant at
  }
  class CustodyEvent {
    +EventType type
    +OrderStatus from
    +OrderStatus to
    +UserId actorId
    +Instant createdAt
  }
  class OrderFSM {
    +transition(order, to, actor, ctx) EventDraft
  }
  class RiskGate {
    +assertRiskAcked(order) void
  }
  class CollectApp {
    +confirmHandover(orderId, userId)
    +collect(orderId, collectorId)
  }
  class CustodyLedger {
    <<interface>>
    +append(draft)
    +listByOrder(id)
  }
  class SlotPolicy {
    +reserve(zone, date, slot) void
  }

  PickupOrder "1" *-- "1..*" OrderItem
  OrderItem --> Category
  PickupOrder "1" o-- "0..1" RiskAcknowledgement
  PickupOrder "1" *-- "1..*" CustodyEvent
  CollectApp --> RiskGate : 只校验Ack
  CollectApp --> OrderFSM
  CollectApp --> CustodyLedger
  OrderFSM --> RiskGate : 迁移Collected前
  SlotPolicy ..> PickupOrder : 建单校验
```

**职责锁定（Minor 修复）：**  
`RiskGate` **仅**校验高风险 Ack；`residentConfirmedAt` 由 `CollectApp.confirmHandover` / `collect` 编排检查（INV-5）。

---

## 4 主路径线框（低保真 5 张）

### W1 居民 · 新建预约

```
+------------------------------------------+
| ETrace  预约回收                    [我的] |
+------------------------------------------+
| 服务区 * [ 下拉: 泉城示范区A        v ]   |
| 地址     [ ________________________ ]   |
| 电话     [ ________________________ ]   |
| 预约日   [ 2026-10-20 ]  时段 [ 09-12 v]|
| 品类明细                                 |
|  [+] 手机 x1   [+] 小家电 x1             |
|                                          |
|        [ 提交预约 ]                      |
| 提示: 必须选择服务区；区外不可约          |
+------------------------------------------+
```

### W2 居民 · 风险确认

```
+------------------------------------------+
| 高风险设备告知 (v1.0)                    |
| · 设备可能残留个人数据                   |
| · 请自行清除或选择到站清除(演示)         |
| ( ) 我已自行清除并声明                   |
| ( ) 请求到站后专业清除(演示)             |
|        [ 确认 ]    [ 取消 ]              |
+------------------------------------------+
```

### W3 回收员 · 任务核验

```
+------------------------------------------+
| 今日任务                                 |
| ---------------------------------------- |
| #E20261020001  Assigned  09-12  区A      |
|   手机x1 小家电x1                        |
|   风险确认: 已完成 / 未完成              |
|   居民交接: [ 已确认 ]                   |
|   [ 揽收完成 ]  [ 拒收... ]              |
+------------------------------------------+
```

### W4 居民 · 监管链时间线

```
+------------------------------------------+
| 订单 #E20261020001   Collected           |
| 时间线                                   |
| * 10:01 ORDER_SCHEDULED                  |
| * 10:20 ORDER_ASSIGNED                   |
| * 10:35 RISK_ACKNOWLEDGED                |
| * 11:02 COLLECTED                        |
|        [ 刷新 ]                          |
+------------------------------------------+
```

### W5 凭证预览

```
+------------------------------------------+
| 回收凭证 (教学演示)                      |
| 订单号: ...  生成时间: ...               |
| 品类明细: ...                            |
| 关键节点: SCHEDULED / COLLECTED / ...    |
| 风险确认: SELF_WIPE_DECLARED @ ...       |
| ---------------------------------------  |
| 本凭证为教学演示，不构成法定环保文书     |
|        [ 下载/打印 ]                     |
+------------------------------------------+
```

---

## 5 导出 Word 提示

1. 用支持 Mermaid 的工具导出为 PNG/SVG（或 VS Code 插件预览截图）。  
2. 插入对应章节：用例图→SRS §2.1；状态图/类图→设计 §4；线框→设计附录或总结「界面说明」。  
