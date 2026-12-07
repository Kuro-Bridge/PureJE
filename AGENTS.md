# PureJE 工程指南（AGENTS）

## 上下文省流铁律（必读）

1. **按需读文档**：动工前仅按当前任务查阅 [docs/README.md](docs/README.md) 路由到的目标文档，不要整目录通读 `docs/`。
2. **禁止读取构建缓存**：严禁扫描或读取 `build/`、`mods/build/`、`.gradle/`、`mods/.gradle/`、`gradle/wrapper/`。
3. **静默最小验证**：日常修改优先跑单模块或单测静默命令（`mise exec java@25 -- ./gradlew :core:test -q --tests <ClassName>`），全量门禁使用 `mise run build:quiet`，避免全量控制台日志刷屏。

---

## 项目概览

**PureJE**（Gradle 坐标 `com.kurobridge:kuroadapter-pure`）是 KuroBridge 的纯 Java 服务端实现——`kurobridge-ws` 协议的 WebSocket/WSS 服务端。与全量线 `Omni`（Paper JAR + Node 子进程）保持协议行为一致，但零 Node.js、零子进程、零 IPC、零嵌入式胶水。

当前仓库模块结构（见 [settings.gradle.kts](settings.gradle.kts) 与 [mods/settings.gradle.kts](mods/settings.gradle.kts)）：

| 模块 / 工程 | 包名 / 定位 | 职责 |
| :--- | :--- | :--- |
| `:core` | `com.kurobridge.pure.core` | 协议层（`protocol/`）、WS/WSS 服务端与会话状态机（`server/`）、业务骨架与配置（`business/`），零平台 API |
| `:plugins:bukkit` | `com.kurobridge.pure` | Paper / Purpur / Leaves / Spigot / CraftBukkit / Folia 适配层 |
| `:plugins:bungee` | `com.kurobridge.pure.bungee` | BungeeCord / Waterfall 代理端适配层 |
| `:plugins:velocity` | `com.kurobridge.pure.velocity` | Velocity 3.x 代理端适配层 |
| `:plugins` | 聚合打包模块 | 通过 `:plugins:shadowJar` 聚合 `:core` 与全插件端，产出唯一 fat JAR `plugins/build/libs/kuroadapter-pure-plugins-*.jar` |
| `mods/` | `com.kurobridge.pure.mod.*` | 独立 Composite Build（`includeBuild("..")` 消费 `:core`），包含 `:common`、Fabric 与 NeoForge 多档位 |

---

## 硬性约束

1. **零胶水**：严禁引入 Node.js、子进程、IPC 或嵌入式对端相关代码、依赖与配置段。
2. **保留兼容标识**：保持 Gradle 坐标（`group = "com.kurobridge"`、`rootProject.name = "kuroadapter-pure"`、Java 包名 `com.kurobridge.pure`）与运行时插件配置目录名 `KuroBridgePure` 不变，避免破坏现有部署兼容性。
3. **依赖白名单**：外部依赖统一收敛于 [gradle/libs.versions.toml](gradle/libs.versions.toml)（见 [docs/development/build.md](docs/development/build.md)）；不引入 Netty、BouncyCastle、Jetty、Gson 等重型库。
4. **严格分层**：`:core` 严禁依赖任何 Minecraft 平台或插件/模组 API；`:plugins:*` 与 `mods/*` 只做平台桥接（事件/命令/调度/生命周期），不做协议编解码或会话状态机。
5. **协议 SSOT 与只读边界**：工作区内姊妹仓 `../Omni`（行为参考）与 `../Protocol`（协议 SSOT + 金样本）严格只读；本仓协议契约通过 `core/src/test/resources/fixtures/` 金样本门禁保证一致性，版本登记于 [core/src/test/resources/fixtures/PIN.md](core/src/test/resources/fixtures/PIN.md)。协议变更时须同步更新 `ProtocolVersions` 常量、刷新金样本并更新 `PIN.md`。

---

## 代码风格

- **Java 工具链与字节码基线**：统一使用 JDK 25 工具链、UTF-8 编码、`-Xlint:all -Werror`；`:core`、`:plugins:bukkit`、`:plugins:bungee` 的 `main` 源集使用 `--release 8`，`:plugins:velocity` 使用 `--release 17`，测试源集保持 `--release 21`；`mods/` 各子模块按自身 Loader 要求设定 `--release`（见 [mods/README.md](mods/README.md)）。
- **格式化**：root 与 `mods/` 均启用 Spotless（`palantirJavaFormat`），提交代码前执行 `mise run format`（修改 `mods/` 时额外执行 `mise run mods:format`）。
- **错误处理与日志**：使用类型化异常（`ProtocolException` / `ConfigException`），禁止静默吞异常；核心日志统一走注入的 `KbLogger`。
- **提交与 Git**：使用简体中文提交信息，前缀遵循 `docs:` / `chore:` / `feat:` / `test:` / `fix:`；仓库 `commit.gpgsign=false`、`core.autocrlf=false`，勿改回。

---

## 工作流与门禁

构建入口统一封装于 [mise.toml](mise.toml)（通过 `mise exec java@25` 锁定 JDK 25，CI 与本地共用同一 Gradle 任务图）：

```bash
mise run build:quiet  # 静默全量门禁：编译 + spotlessCheck + 全量测试（推荐）
mise run build        # 完整输出门禁（等价 CI：./gradlew build）
mise run format       # Spotless 格式化修复（根工程）
mise run jar          # 打包插件端唯一 fat JAR（clean :plugins:shadowJar -> plugins/build/libs/kuroadapter-pure-plugins-*.jar）
mise run mods:build   # 独立构建与测试 mods/（含 Spotless 与 4 档 Mod JAR 打包）
mise run mods:format  # Spotless 格式化修复（mods/）
mise run fixtures     # 从 npm @kuro-bridge/protocol 刷新金样本（显式任务，需网络）
```

- 单模块 / 单测静默验证：`mise exec java@25 -- ./gradlew :core:test -q --tests <ClassName>`。
- 若控制台输出乱码，设置 `JAVA_TOOL_OPTIONS="-Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8"`。
- 自动化护栏：`.github/workflows/ci.yml`（PR / main 门禁）、`.github/workflows/sync-protocol.yml`（协议金样本同步 PR）、`.github/workflows/triage.yml`（自动分诊与打标）、`.github/dependabot.yml`（依赖与 Action 更新）。

---

## 文档地图

按需检索，完整索引见 [docs/README.md](docs/README.md)：

- **系统架构**：[架构总览](docs/architecture/overview.md) · [线程模型](docs/architecture/threading.md) · [平台事件矩阵](docs/architecture/platform-events.md) · [已知边界](docs/architecture/limits.md)
- **协议规格**：[线上格式](docs/protocol/wire-format.md) · [帧目录](docs/protocol/messages.md) · [会话与握手](docs/protocol/session.md)
- **模块实现**：[WS 服务端](docs/modules/core-server.md) · [配置体系](docs/modules/core-config.md) · [Paper 插件](docs/modules/paper-plugin.md) · [命令链路](docs/modules/paper-commands.md)
- **构建与测试**：[构建与依赖](docs/development/build.md) · [测试与门禁](docs/development/testing.md) · [插件端说明](plugins/README.md) · [模组端说明](mods/README.md)
