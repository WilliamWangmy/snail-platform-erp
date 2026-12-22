# snail-platform-erp
本项目旨在为企业建设一套一体化 ERP 系统，打通财务、采购、销售、库存、生产等核心业务环节，消除部门间数据孤岛，实现业务数据与财务数据的实时联动。项目将围绕“业财一体、流程规范、数据可视”三大目标展开：通过统一的主数据与业务流程，规范采购到付款、销售到收款、生产到成本核算等端到端流程；通过库存与财务的实时对接，提升成本核算准确性与库存周转效率；通过管理驾驶舱与报表体系，为管理层提供及时、准确的经营决策依据。项目采用分阶段实施策略，先完成核心模块上线与数据迁移，再逐步扩展至人力资源、项目管理等扩展模块，最终形成覆盖企业主要资源、支撑业务持续增长的数字化管理平台。

## M0 工程骨架

工程结构遵循 `docs/项目建设/项目结构与模块设计方案.docx`。当前仓库仅保留工程骨架、目录结构与包命名占位，不包含业务实现代码；具体功能实现须以专项设计文档先行。

- `pom.xml`：Monorepo 聚合父 POM，仅负责模块聚合与继承链，不声明依赖、插件或版本号
- `snail-platform-bom/`：独立统一 BOM，统一管理依赖版本、构建插件版本、Java 编译配置与模块版本，并作为根 POM 的父 POM
- `snail-platform-framework/`：技术共享内核（core / bootstrap / web / data / security / i18n / event / remote / archunit / test 及可选适配器）
- `snail-platform-modules/`：平台底座（gateway / iam / hrm / mdm / ipaas / data）、ERP 核心业务、支撑服务与 BFF
- `snail-platform-assembly/`：默认装配（`snail-platform-app`、`snail-erp-app`）与预置组合（`snail-hrm-app`、`snail-trade-app`、`snail-full-app`）
- `snail-platform-frontends/`：共享前端 SDK 与 11 个 PC 前端、移动端目录骨架
- `deploy/`：Nginx / APISIX / Docker Compose / Helm / Nacos 部署资产骨架
- `scripts/`：装配构建、架构校验与网关配置生成脚本

### 构建与校验

```bash
# 编译全量模块
mvn -B -DskipTests compile

# 执行测试阶段（当前骨架暂无测试用例）
mvn -B test

# 构建单个装配组合
bash scripts/build-assembly.sh snail-platform-assembly/snail-platform-assembly-presets/snail-trade-app -DskipTests

# 架构校验脚本入口（当前骨架暂无架构测试用例）
bash scripts/verify-arch.sh
```

### 版本迭代

项目版本与各业务服务版本统一在 `snail-platform-bom/pom.xml` 的 `properties` 中维护：

- 项目版本（`revision`）：作用于 BOM、框架模块与装配模块；
- 业务服务版本（`snail.<platform|erp>.<service>.version`）：同一服务的 api / core / starter 共用同一版本。

```bash
# 查看当前项目版本与所有业务服务版本
bash scripts/bump-version.sh list

# 迭代项目版本
bash scripts/bump-version.sh project 1.1.0-SNAPSHOT

# 迭代指定业务服务版本
bash scripts/bump-version.sh service snail-erp-purchase 1.2.0-SNAPSHOT
```

版本约束见 `docs/项目建设/技术选型清单.docx`，模块边界、元数据与装配约定见 `docs/项目建设/项目结构与模块设计方案.docx`。
