# 构建与依赖

Gradle 多模块工程（`settings.gradle.kts` 包含 `core`、`plugins:bukkit`、`plugins:bungee`、`plugins:velocity`，以及独立 Composite Build `mods/`），坐标 `com.kurobridge:kuroadapter-pure`。构建入口为 `mise` tasks（定义于 `mise.toml`），CI 走原生 `./gradlew`，两边共用同一条任务图。

## 常用命令

```bash
mise run build:quiet  # 静默门禁：编译 + spotlessCheck + 全部测试
mise run build        # 完整输出门禁（= CI ./gradlew build）
mise run format       # 格式化修复（spotlessApply，提交前跑）
mise run jar          # 确定性重打插件端唯一产物：clean + :plugins:shadowJar
mise run mods:build   # 独立构建 mods/（Fabric / NeoForge，含 Spotless 与单测）
mise run mods:format  # 模组端格式化修复
mise run fixtures     # 金样本机械刷新（需网络，显式任务；见 testing.md）
```

`mise` 经 `mise exec java@25` 保证 JDK 25；偶用原生命令：`mise exec java@25 -- ./gradlew <task>`。

## 工具链与苛刻度（根 `build.gradle.kts` 统一收敛）

- Java 工具链 **25**；UTF-8；`-Xlint:all -Werror`。
- 字节码分层：`:core`、`:plugins:bukkit`、`:plugins:bungee` 的 **main 源集 `options.release = 8`**（`--release 8` 同时是 Java 9+ SE API 误用的机器门禁）；`:plugins:velocity` 使用 `options.release = 17`；测试源集保持 `options.release = 21`。
- `:plugins:bukkit` compileClasspath 显式声明消费者属性 `TargetJvmVersion = 21`（对齐 `paper-api` 元数据口径，否则变体选择器拒绝解析），并配 `-Xlint:-options` 与 `-Xlint:-classfile` 压制预期内类文件元数据噪音。
- Spotless + `palantirJavaFormat`（root 与 `mods/` 一致）；测试统一 JUnit Platform；根项目与分组容器 `:plugins` 的默认空壳 `jar` 禁用。

## 产物

- **插件端唯一可装产物**：`plugins/build/libs/kuroadapter-pure-plugins-*.jar`（`:plugins:shadowJar` fat JAR，内含 `:core`、`:plugins:bukkit`、`:plugins:bungee`、`:plugins:velocity`）。
  - 采用经典 `plugin.yml`（`api-version: '1.13'`）、`bungee.yml` 与 `velocity-plugin.json`。
  - 重定位第三方库（`com.fasterxml.jackson` → `com.kurobridge.pure.libs.jackson`、`org.java_websocket` → `com.kurobridge.pure.libs.websocket`），排除 `org.slf4j:slf4j-api`（各服务端运行期自带），并配置 `duplicatesStrategy = EXCLUDE` 避免 Paper `PluginRemapper` 拒绝重复 `META-INF/LICENSE/NOTICE`。
- **模组端产物**：`mods/` 独立产出的 Fabric / NeoForge 各档位 JAR（详见 [mods/README.md](../../mods/README.md)）。

已知坑：`build` 目标下的 `shadowJar` 可能因 up-to-date 被跳过（jar mtime 不刷新），需要确定性重打请使用 `mise run jar`（先 `clean`）。gradle 输出乱码时设置 `JAVA_TOOL_OPTIONS="-Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8"`。

## 依赖白名单

根工程版本单一锚 = `gradle/libs.versions.toml`（具体版本号以该文件为准）。白名单之外零引入：

| 依赖 | 范围 | 理由 |
| :--- | :--- | :--- |
| `com.fasterxml.jackson.core:jackson-databind` | `:core` `implementation` | JSON/JSONC 编解码（帧解析 + 配置加载） |
| `org.java-websocket:Java-WebSocket` | `:core` `implementation` / `:plugins:bukkit` `compileOnly` | WS 服务端实现；MIT 许可 |
| `io.papermc.paper:paper-api` | `:plugins:bukkit` `compileOnly` | Bukkit/Paper 插件 API，运行期由服务端提供 |
| `org.apache.logging.log4j:log4j-core` | `:plugins:bukkit` `compileOnly` | vanilla 命令输出捕获（[paper-commands.md](../modules/paper-commands.md)），运行期由服务端自带 |
| `net.md-5:bungeecord-api` | `:plugins:bungee` `compileOnly` & `testImplementation` | BungeeCord/Waterfall 代理端 API |
| `com.velocitypowered:velocity-api` | `:plugins:velocity` `compileOnly` & `testImplementation` | Velocity 3.x 代理端 API |
| `org.junit:junit-bom` + jupiter + launcher | `test` | JUnit 5 |
| `com.diffplug.spotless` / `com.gradleup.shadow` | 构建插件 | 格式化 / fat JAR 打包与重定位 |

不引入 Netty、BouncyCastle、Jetty、Gson 等更重方案；TLS 使用 JDK `javax.net.ssl`，Java-WebSocket 的 `Protocol`/`Draft_6455` 已满足子协议协商。

## CI（`.github/workflows/ci.yml`）

单 job `gate`（`ubuntu-latest`），push 到 `main` 与全部 PR 触发：`checkout` → `setup-java`（temurin 25）→ `setup-gradle` → `./gradlew build --console=plain`。

**零网络特性**：`build` 不触发 `refreshFixtures`，fixtures 全部 git 跟踪在库，CI 仅需 Maven Central 与插件端仓库可达（金样本机制见 [testing.md](testing.md)）。
