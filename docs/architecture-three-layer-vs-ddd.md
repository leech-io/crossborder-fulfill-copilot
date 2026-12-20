# 传统三层架构 vs DDD 四层架构对比指南（基于 CrossBorder-Fulfill-Copilot 实战）

> 本文档结合本仓库 `services/java-core`（JDK 21 + Spring Boot 3.4 + MyBatis-Plus 3.5.9）与 `services/ai-engine`（Python 3.12 + LangGraph）的真实源码，直观对比**传统三层架构（贫血模型）**与**务实版 DDD 四层架构（充血模型 + 依赖倒置）**的核心差异、适用边界与高频面试问答。

---

## 一、可视化架构对比（Mermaid，推荐在 GitHub / IDEA Markdown 预览）

```mermaid
flowchart TB
    subgraph L3["传统三层架构（依赖自上而下强耦合）"]
        direction TB
        C1["1. Controller 表现层\nOmsInternalController / WmsInternalController"]
        S1["2. Service 业务层（胖服务一锅炖）\n@Transactional 事务 + Redisson 锁\n+ 负毛利/超长/偏远算账公式 + 直接调 Mapper"]
        M1["3. Mapper / DAO 持久层\nOmsMapper + XML / RedissonLockManager"]
        E1["DTO / Entity\n（贫血空壳，只有字段无行为）"]
        DB1[("MySQL / Redis")]

        C1 --> S1
        S1 --> M1
        M1 --> DB1
        E1 -. 被传来传去 .-> S1
    end

    subgraph L4["DDD 四层架构（所有依赖箭头指向最内层 Domain）"]
        direction TB
        IF["1. Interfaces 接口适配层\nrest/*Controller + GlobalExceptionHandler + dto/*Dtos"]
        APP["2. Application 应用编排层（很薄）\n*AppServiceImpl：仅管 @Transactional 与流程目录"]
        DOM["3. Domain 领域核心层（零 Spring/MyBatis/Redisson 依赖！）\nmodel/ 充血 JDK21 record（FulfillmentOrder / SkuFinancialHealth）\nservice/ 纯领域服务（ReplenishmentDomainService / FreightPricingDomainService）\nrepository/ 领域仓储与外部端口接口（OmsOrderRepository / DistributedLockPort）"]
        INF["4. Infrastructure 基础设施层（可插拔实现）\nMyBatis*Repository + Mapper/XML\nRedissonLockAdapter + 3 平台 Adapter + DomainServiceConfig"]
        DB2[("MySQL / Redis")]

        IF --> APP
        APP --> DOM
        INF -->|"implements（依赖倒置 DIP）"| DOM
        INF --> DB2
    end
```

### 纯文本结构对比（终端阅读零错位版）

#### 1) 传统三层架构（重构前：依赖一路向下）

```text
[1. Controller 表现层]  OmsInternalController / WmsInternalController
        │  依赖
        ▼
[2. Service 业务层（一锅炖）]  OmsRerouteServiceImpl / WmsReplenishmentServiceImpl
        │  • 事务控制 @Transactional + 拼锁键调 Redisson
        │  • 负毛利 / 超长 / 偏远等全部算账公式挤在一起
        │  • 直接耦合 MyBatis Mapper（DTO/Entity 只是贫血空壳）
        ▼  强依赖底层框架
[3. Mapper / DAO 持久层]  OmsMapper + XML / RedissonLockManager
        │
        ▼
   (MySQL / Redis)

痛点：
- 业务规则与 MyBatis/Redis 绑死，换组件或新增入口容易改漏引发资损；
- 测算账公式也要 Mock 一堆 Mapper；
- ServiceImpl 越长越胖，动辄上千行难以维护。
```

#### 2) DDD 四层架构（当前方案：核心 `Domain` 零框架依赖，外层反向依赖内层）

```text
[1. Interfaces 接口适配层]
    ├── rest/   6 个 InternalController + GlobalExceptionHandler
    └── dto/    6 组请求响应 DTO（OmsDtos / WmsDtos / TmsDtos / ...）
        │  依赖
        ▼
[2. Application 应用编排层（薄编排）]
    ├── service/       7 个 *AppService 接口
    └── service/impl/  7 个 @Service 实现类（只管 @Transactional 事务、锁协调、调用目录）
        │  依赖（领域模型 + 领域服务 + 仓储接口）
        ▼
╔══════════════════════════════════════════════════════════════════╗
║ [3. Domain 领域核心层] —— 100% 零 Spring / MyBatis / Redisson 依赖 ║
║   • model/      充血 JDK 21 record：FulfillmentOrder（聚合根）、   ║
║                 InventoryItem、SkuFinancialHealth、               ║
║                 CarrierRatePolicy、SettlementVariance             ║
║   • service/    纯领域服务（0 Mock，3ms 单测）：                   ║
║                 ReplenishmentDomainService、                      ║
║                 FreightPricingDomainService、                     ║
║                 UpstreamOrderGuardDomainService                  ║
║   • repository/ 端口与仓储接口（由 Domain 定义规范）：             ║
║                 OmsOrderRepository、WmsInventoryRepository、      ║
║                 TmsRateRepository、FinSettlementRepository、      ║
║                 DistributedLockPort、PlatformSyncAdapter         ║
╚══════════════════════════════════════════════════════════════════╝
        ▲
        │  implements（依赖倒置 DIP：底层实现反向适配领域层接口！）
        │
[4. Infrastructure 基础设施层]
    ├── config/                  RedissonConfig + DomainServiceConfig（装配纯 DomainService Bean）
    ├── persistence/mapper/      MyBatis-Plus 3.5.9 4 个 @Mapper + resources/mapper/*.xml
    ├── persistence/repository/  MyBatisOmsOrderRepository 等 4 个仓储实现
    ├── lock/                    RedissonLockAdapter（实现 DistributedLockPort）
    └── adapter/                 AmazonSpApiAdapter / MercadoLibreAdapter / TikTokShopAdapter
        │
        ▼
   (MySQL / Redis)
```

---

## 二、真实业务请求逐行对照（以 `POST /internal/wms/replenishment/calc` 为例）

| 对比维度 | 传统三层（重构前） | DDD 四层（当前 `main`） |
| :--- | :--- | :--- |
| **谁查库？** | `WmsReplenishmentServiceImpl` 直接调 `WmsMapper` | `WmsReplenishmentAppServiceImpl` 调领域接口 `WmsInventoryRepository`，由 `MyBatisWmsInventoryRepository` 调 `WmsMapper` 并装配充血对象 |
| **谁判断负毛利阻断？** | 写在 `ServiceImpl` 的 `if` 中（新增定时任务/批处理入口容易复制粘贴改漏） | 唯一真相收拢在值对象 `SkuFinancialHealth.isReplenishmentBlocked()` |
| **谁算可售天数 & 超龄？** | 混在 `ServiceImpl` 里手动拼 `BigDecimal` | 内聚在实体 `InventoryItem.calculateDaysOfSupply()` / `isAgedOverThreshold()` |
| **谁算海空补货件数？** | 与查库、日志混在同一个大方法里 | 独立在零框架依赖的 `ReplenishmentDomainService.evaluate(item, health)` |
| **单元测试怎么写？** | 必须 `@ExtendWith(MockitoExtension.class)` + `@Mock WmsMapper` | 直接 `new ReplenishmentDomainService()`，**0 Mock、7 毫秒跑完** |

---

## 三、DDD 实战三大高频核心问题速查

### Q1：为什么 `MyBatisOmsOrderRepository` 要包一层 `OmsMapper`？不是多此一举吗？

在单表简单查询上看起来像“透传”，但它承担了 `Mapper` 绝对不该干的 **3 件核心职责**：
1. **组装完整聚合根，隐藏多表拆分细节**：MySQL 里订单头在 `oms_order`、明细在 `oms_order_item`，`MyBatisOmsOrderRepository.findFulfillmentOrderByNo()` 一次装配出完整的 `FulfillmentOrder` 聚合根，上层无需关心底下查了几张表。
2. **数据行 → 充血领域对象翻译**：`Mapper` 只映射冷冰冰的数据库行（`InventorySnapshot` / `SettlementEntry`），`Repository` 负责包装成带行为的 `InventoryItem` / `SettlementVariance`。
3. **隔绝持久化框架与多源扩展**：把 `@Mapper`、`QueryWrapper` 等 MyBatis 细节锁死在 `infrastructure/`；未来加 **Redis 旁路缓存**、切 **ES** 或换 **JPA**，只改 `MyBatis*Repository` 一个类，上层零感知。

---

### Q2：聚合根（Aggregate Root）、普通实体（Entity）、值对象（Value Object）怎么区分？

| 概念 | 一句话判断标准 | 汽车比喻 | 本项目真实类 |
| :--- | :--- | :--- | :--- |
| **值对象（VO）** | 无唯一 ID、只看属性值是否相等、天然不可变 | 胎压 `2.5 bar`、颜色“黑色” | `SkuFinancialHealth`、`CarrierRatePolicy`（JDK 21 `record`） |
| **普通实体（Entity）** | 有唯一 ID，但不能独立存活，必须依附于聚合根 | 4 个轮胎（不能绕过整车私自拆换） | 订单明细行 `OrderItemDto`（`oms_order_item`） |
| **聚合根（Aggregate Root）** | 整组关联对象的唯一对外门神，负责保护整组数据一致性 | 整辆汽车（唯一车架号 VIN） | `FulfillmentOrder`（打包订单头 + 全部明细） |

**两条铁律**：
1. **一个聚合只配一个 Repository**（只有 `OmsOrderRepository`，绝不单独建 `OmsOrderItemRepository` 绕过聚合根直改子表）；
2. **整单一致性校验必须由聚合根统一把关**（如 `FulfillmentOrder.assertReadyForReroute()` 检查全明细已映射、`buildSortedLockKeys()` 对整单所有 SKU 按字典序生成锁键防死锁）。

---

### Q3：什么时候逻辑放 Entity/VO，什么时候放 DomainService，什么时候放 ApplicationService？

记住 **3 秒判别口诀**：
- **只靠自己肚子里的字段就能算清楚的事** → 放 **Entity / Value Object**（如 `InventoryItem.isAgedOverThreshold()`、`SkuFinancialHealth.isReplenishmentBlocked()`、`CarrierRatePolicy.evaluateQuote()`）。
- **必须把 2 个及以上平级领域对象凑一块协作算账、放谁肚子里都别扭的事** → 放 **DomainService**（如 `ReplenishmentDomainService.evaluate(InventoryItem, SkuFinancialHealth)`、`FreightPricingDomainService.compareChannels(req, List<CarrierRateRule>)`）。
- **涉及查库、开 `@Transactional` 事务、加 Redisson 分布式锁、发 HTTP/MQ、打日志的流程串联** → 放 **ApplicationService**（如 `OmsRerouteAppServiceImpl.rerouteOrder(...)`）。

**两条“伪 DDD”避坑红线**：
1. 切忌把所有规则全堆进 `DomainService` 让实体退化成空壳（换皮三层）；
2. 切忌在 `DomainService` 里写 `@Transactional` 或注入 `Mapper` / `RedissonClient`（污染领域纯度）。

---

## 四、本项目双服务 DDD 四层完全对称对照

| DDD 层级 | Java Core (`services/java-core`) | Python AI Engine (`services/ai-engine`) |
| :--- | :--- | :--- |
| **① 接口适配层** | `interfaces/rest/` (Spring MVC) + `interfaces/dto/` | `interfaces/api.py` (FastAPI SSE) + `interfaces/mcp_server.py` (FastMCP) |
| **② 应用编排层** | `application/service/` + `service/impl/`（事务与锁编排） | `application/agent_orchestrator.py` (LangGraph) + `copilot_app_service.py` |
| **③ 领域核心层（零框架依赖）** | `domain/model/` + `domain/service/` + `domain/repository/` | `domain/model.py` + `domain/policies.py` (`sqlglot`/预算/RRF) + `domain/ports.py` |
| **④ 基础设施层** | `infrastructure/persistence/` (MyBatis-Plus+XML) + `lock/` + `adapter/` | `infrastructure/` (DeepSeek 路由 + Redis Checkpointer + Hybrid RAG + Java Core ACL) |

---

## 五、面试答辩要点（怎么讲出“真落地过”的工程权衡）

> **面试官问：DDD 看着层级变多了，你们项目为什么要上 DDD，会不会过度设计？**
>
> **实战答法**：
> “简单后台 CRUD 用三层最快，没必要硬套 DDD。但跨境供应链里的 **OMS 改派防死锁、WMS 负毛利熔断补货、TMS 超长/偏远附加费计费、FIN T+14 对账** 属于规则密集且高频演进的核心子域。我们采用的是**务实版 DDD**：不搞教条式的 PO/DO/DTO 三重冗余拷贝，但死守最值钱的三条边界——充血 `record` 收拢单一事实规则、`domain/` 零 Spring/MyBatis/Redisson 依赖、通过 `Repository/Port` 隔离底层框架和外部平台，换来核心算账规则 3ms 零 Mock 单测、以及规则变更零散落漏改。”
