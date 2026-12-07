# 金样本 pin 记录

## 机制：npm 包机械刷新

fixtures 不再手工拷贝。`:core` 提供 **`refreshFixtures`** 任务（显式调用，不挂入 build/check 依赖图）：优先读取 `-PprotocolVersion`（缺省时从 `ProtocolVersions.PROTOCOL_VERSION` 正则提取）→ 机械推导 `v<主.次>` 目录名与 npm registry tarball URL → 下载解包 → **整体替换** `core/src/test/resources/fixtures/<v主.次>/`（JSON + SHA256SUMS），并删除其余陈旧 `v*` 目录（机械 bump 不留孤儿）。新版本未发布时任务报 404 并指路：先在 Protocol 发版并 npm publish，再同步常量与金样本。

**仓内 fixtures 是 pin 的物化**：git 跟踪在库，常规构建/测试零网络、离线构建不受影响；刷新属显式动作、需网络。刷新结果不靠本表保证——由下方常驻守卫裁决。

## 守卫三件套（单一权威，常驻）

全部落在 `com.kurobridge.pure.core.fixtures.FixtureConformanceTest`，每次测试必跑：

1. **SUMS 逐文件哈希**：解析 `SHA256SUMS`，逐条校验文件存在 + SHA-256（`MessageDigest`）一致；
2. **集合一致性**：SUMS 清单集合 == 目录下实际 `*.json` 集合（多出/缺失都报错）；
3. **版本↔目录推导**：夹具目录名由 `ProtocolVersions.PROTOCOL_VERSION` 推导（例如 `1.0.0` → `v1.0`），推导目录必须存在且就是测试消费的目录（协议常量与夹具版本漂移即失败，不静默测旧目录）。

## 来源登记（当前 pin）

| 项目 | 值 |
| :--- | :--- |
| 来源 | npm 包 `@kuro-bridge/protocol@1.0.0`（金样本随主包分发） |
| 上游 tag | `v1.0.0` |
| tarball URL | `https://registry.npmjs.org/@kuro-bridge/protocol/-/protocol-1.0.0.tgz` |
| dist.integrity | `sha512-GISncJOAiE8JS9NXF/d4G8jEIaL+Gbn4yi/LWWBfqclVXd8oyNMZuE6W9P37WptZB3xcQEiWA4x4f5IOekw/qQ==` |
| 协议版本 | 1.0.0 |
| 目录 | `fixtures/v1.0/`（`handshake` / `frames` / `tolerance` + `SHA256SUMS`） |

## runbook

```bash
mise exec java@25 -- ./gradlew :core:refreshFixtures                        # 机械刷新（需网络）
mise exec java@25 -- ./gradlew :core:test --tests "*FixtureConformanceTest*" # 守卫三件套裁决刷新结果
mise run build:quiet                                                         # 全量门禁
```

## 协议 bump 流程

Protocol 发新版本 → npm publish → 同步本仓 `ProtocolVersions` 常量副本 → `./gradlew :core:refreshFixtures`（机械拉取新包并整体替换目录）→ 全量门禁 `./gradlew build`（守卫三件套即时验证刷新完整性，协议 bump 在 PR diff 中逐字节可审）→ 更新本表来源登记行。
