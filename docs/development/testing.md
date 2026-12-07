# 测试与金样本门禁

核心与通用逻辑测试分布在 `:core`、`:plugins:bungee`、`:plugins:velocity` 与 `mods/:common`（`:plugins:bukkit` 与模组端 Loader 入口靠 `:core`/`mods/:common` 覆盖 + 真机验证），统一使用 JUnit 5，`mise run build:quiet` / `mise run mods:build` 分别执行。测试体系分两层：**自有单测**（逐类行为）+ **金样本一致性门禁**（与 Protocol SSOT 对表）。

## 自有单测

主要覆盖位于 `core/src/test/java/com/kurobridge/pure/core/`：

| 测试类 | 覆盖面 |
| :--- | :--- |
| `protocol.FrameCodecTest` | 帧往返还原、wire 骨架各拒绝分支、请求帧缺 id 与事件帧带 id 的第二段拒绝、未知字段剥离、出帧单行 JSON |
| `protocol.VersionCompatTest` | 主版本相同兼容、不同不兼容、格式非法不兼容 |
| `business.ConfigLoaderTest` | 合法解析与去重保序、缺省补齐、各配置段非法分支、多余字段剥离、文件加载失败 |
| `business.ConfigBindingStoreTest` | 初始表、replace 变化通知、相同集合 no-op、空集清空、不可变视图 |
| `business.ConfigBootstrapTest` | 生成形状 round-trip、token 32 位 hex 随机生成、既有文件保留、父目录创建与 token 门禁矩阵 |
| `business.ConfigReloadReportTest` | 无变化、热更与待重启分组 diff |
| `business.AdminTableTest` / `ForwardRulesTest` / `MessageFormatterTest` / `WhitelistServiceTest` / `TpsSamplerTest` | 分级命令权限、双向转发与过滤规则、消息渲染、白名单自助与审批流、TPS 滑动窗口采样 |
| `business.BridgeRelayTest` / `BridgeRuntimeTest` / `ExtendedEventsAndMultiServerTest` | 事件 fan-out、多服标识注入、生命周期启停与热重载协调 |
| `server.PeerSessionTest` | 状态机全矩阵（握手、能力协商、鉴权、超时、Ping/Pong、空闲重置、未知帧、chat/command/query、关停 1001） |
| `server.PureWsServerTest` | 真实回环：端口占用、子协议握手、缺失子协议 HTTP 400、关服 close 1001、broadcast 送达数 |
| `server.CommandOutputChunkerTest` / `StatusCountsTest` / `TlsContextFactoryTest` | 长输出按行/字符分段（含代理对保护）、quit 窗口在线数口径、TLS 证书库与 PEM 加载 |
| `fixtures.FixtureConformanceTest` | 金样本门禁（见下节） |

测试工具位于 `server.Fakes`（`ManualScheduler`、`FakeConnection`、`CollectingLogger`、`RecordingHooks`）。代理端与模组公共层另在 `plugins/bungee`、`plugins/velocity` 与 `mods/common` 下配有对应单测。具体用例数不落本文档，以 `mise run build:quiet` / `mise run mods:build` 实跑输出为准。

## 金样本一致性门禁

协议契约的 SSOT 在 Protocol 仓；两仓一致性靠其发布的**金样本**（golden fixtures）逐帧对表。`core/src/test/resources/fixtures/<v主.次>/` 是 pin 的物化（git 跟踪在库）：**常规构建/测试零网络**。当前 pin 的来源登记（npm 包版本 / tarball URL / `dist.integrity`）见 [PIN.md](../../core/src/test/resources/fixtures/PIN.md)。

### 守卫三件套（`FixtureConformanceTest`，每次测试必跑）

1. **SUMS 逐文件哈希**：解析 `SHA256SUMS`，逐条校验文件存在 + SHA-256（`MessageDigest`）一致——内容被改动或拷贝失真即失败；
2. **集合一致性**：清单集合 == 目录下实际 `*.json` 集合（多出或缺失都报错）；
3. **版本↔目录推导**：夹具目录名由 `ProtocolVersions.PROTOCOL_VERSION` 推导（例如 `1.0.0` → `v1.0`），推导目录必须存在且就是消费目录——协议常量与夹具版本漂移即失败，不静默测旧目录。

### 逐帧消费与行为断言

- `@TestFactory` 动态发现目录内全部 JSON 逐份消费，按 `expect.schema`：
  - `accept` → 每帧按 `dir`（`peer->server` → `InboundFrames.validate`；`server->peer` → `OutboundFrames.validate`）先过 wire 骨架再过具体帧型校验，必须通过；
  - `reject` + `stage=wire` → `FrameCodec.parseWire` 必抛 `WireFormatException`；
  - `reject`（dispatch）→ 骨架通过但方向校验必抛 `FrameValidationException`。
- `expect.behavior.reply/close` 非空的样本额外跑**行为断言**：用 `PeerSession` + `FakeConnection` + `RecordingHooks` 跑首帧（非 hello 样本先内部握手），断言回执帧与金样本语义等价、close code/reason 精确一致、或无回执/不关闭。

## 金样本刷新（`refreshFixtures`）

显式任务 `:core:refreshFixtures`（`mise run fixtures`，需网络，**不挂入 build/check 依赖图**）：

1. 优先读取 `-PprotocolVersion`，缺省时从 `ProtocolVersions.java` 正则提取 `PROTOCOL_VERSION`，机械推导目录名 `v<主.次>` 与 npm tarball URL；
2. 下载解包（404 → 指路先在 Protocol 发版并 npm publish；系统 `tar` 解包，不引解压依赖）；
3. 校验包内 `SHA256SUMS` 存在 → **整体替换** `fixtures/<v主.次>/` 并删除其余陈旧 `v*` 目录（机械 bump 不留孤儿）；
4. 任务输出提示后续手工步骤（更新 `PIN.md` 登记 → 跑 `FixtureConformanceTest` 验证 → 全量 `build` 后随协议 bump 同批提交）。

仓库另配有 `.github/workflows/sync-protocol.yml`，支持每日定时、手动或 `repository_dispatch`（`protocol-published`）比对 npm `@kuro-bridge/protocol` 最新版本与 `PIN.md`，若落后则自动拉取最新金样本发起 PR 并提醒核对 Java 侧协议。

### 协议 bump 流程

Protocol 发版并 npm publish → 同步本仓 `ProtocolVersions` 常量副本（[wire-format.md](../protocol/wire-format.md)）→ `refreshFixtures` 机械拉取 → 全量门禁（bump 在 PR diff 中逐字节可审）→ 更新 `PIN.md` 来源登记。
