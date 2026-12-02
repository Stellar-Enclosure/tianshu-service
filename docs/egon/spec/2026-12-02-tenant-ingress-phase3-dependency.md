# Phase 3 Draft-07 验证器依赖评审

状态：用户已通过本聊天的依赖问题明确批准该限定范围；允许仅天枢 Admin 新增所列依赖并验证现有 Jackson 组合。其余 Phase 3 源码调查、权限隔离、幂等开通和事务设计继续进行。

## 已核实的缺口

天枢 Admin 最终 Phase 2 Surefire 实际 classpath 包含 SnakeYAML 2.6、Jackson 2.21.7、victools jsonschema-generator 5.0.0。扫描全部依赖 JAR 未发现 Draft-07 JSON 实例验证器。victools 是 Schema 生成器，不验证 YAML 对应 JSON 是否满足既定 Schema。既有 OutboxSchemaValidator 验证数据库结构，也不能复用完成该要求。

用户要求严格执行 tenant-ingress.schema.json 的 Draft-07，不宜另写通用 JSON Schema 引擎或将局部字段检查称作完整 Schema 验证。

## 建议的唯一新增依赖

- 坐标：com.networknt:json-schema-validator:2.0.5，仅 tianshu-service/stellar-enclosure-tianshu-admin/pom.xml。
- 版本线：2.x 使用 Jackson 2；不引入 Jackson 3，不改工作区父 POM、其他服务 POM 或现有 Jackson 版本。解析仍使用现有 SnakeYAML 和 Spring 管理 Jackson。
- 传递影响：新增验证器及 com.ethlo.time:itu:1.14.0；Jackson databind/YAML 和 SLF4J 继续由现有依赖管理解析。仅在本模块排除验证器传递的 Jackson artifact，明确复用已批准 Jackson 2.21.7，避免 Maven 最近路径意外换版。网络加载外部 Schema/URI 禁用，Schema 仅来自校验和固定的 classpath 资源。
- 不引入 optional Joni/GraalJS。冻结 Schema 的正则仅采用双方等价的 ASCII 字符类和量词，测试包含尾换行、大小写、Unicode 和边界；不宣称支持调用方任意 ECMA-262 正则。
- 风险：该发行 POM 默认使用 Jackson 2.22.1；本模块现有 Jackson 2.21.7 的组合必须实际编译及正反例验证。若不兼容，先报告，不自动升级 Jackson 或其他依赖。

## 验证与撤回

批准后先检查 dependency tree/convergence 与实际 classpath，再测试 Draft-07 全部已使用关键字、oneOf、additionalProperties、contains/uniqueItems、长度/数量、UTF-8 256KiB、100 tenants，以及安全 YAML 拒绝矩阵。禁止外部资源请求。完整 Phase 3 测试还覆盖并发、事务 rollback 和权限旁路。

该引入仅影响离线/隔离开发和本地提交；不推送 Maven，不构建部署镜像，不接 pve-test 数据库。若引入未批准，保持 POM 和依赖缓存原状，不执行依赖下载，继续不依赖该验证器的工作。

官方依据：[2.x/3.x 升级兼容说明](https://github.com/networknt/json-schema-validator/blob/master/doc/upgrading.md)、[2.0.5 release](https://github.com/networknt/json-schema-validator/releases/tag/2.0.5)、[对应已核实的 POM](https://github.com/networknt/json-schema-validator/blob/1fedf7133bb9ba4b41c7e3575abea01a6d5b61d0/pom.xml)。

## 已完成验证

限定引入已随 `0b06f615be2efea2d9b737e47d8794fe0ed66730` 本地提交。完整有效 Maven 依赖集合比较仅新增 networknt 2.0.5 与 itu 1.14.0；现有 Jackson2 2.21.7、SnakeYAML 2.6 及基线已有的 Jackson3 路径与版本均未改变。实际 Draft-07 引擎、Schema checksum、远程/文件资源拒绝和解析边界均通过隔离执行。该结果是源码与本地 classpath 验证，未发布后端制品或部署环境。[实施与依赖树证据](../plan/2026-12-02-02-20-tenant-ingress-phase3-intake.md)。
