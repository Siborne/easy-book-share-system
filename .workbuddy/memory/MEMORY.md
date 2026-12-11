# 项目长期记忆

## 项目
- 名称：图书漂流与借阅共享系统（`book-share`），路径 `D:\Siborne\book-drifting-sharing-system`
- 定位：课程设计，单体分层 + Thymeleaf；文档见 `docs/01~04`
- 代码状态：0 行，阶段 3（T-301）起才写 Java

## 环境（机房，2026-12 实测）
- JDK：`C:\Program Files\Java\jdk-11`（PATH 默认是 21，必须用 `scripts/00-env.bat` 前置）
- Maven 3.8.8；MySQL 8.0.25 `root/123456`，库 `book_share`
- Redis 5.0.14.1：`D:\Siborne\redis`，6379，无密码，用 `01-start-redis.bat` 启停
- RabbitMQ：**未安装**，本期延期；阶段 9 前不要引入 `spring-boot-starter-amqp`
- 上传目录：`D:\Siborne\upload\book`（项目外，勿改回项目内）
- 无 Docker；Docker 方案见 docs/04 附录 E

## 约定
- `sql/schema.sql` 是破坏性重建（DROP+CREATE）；`sql/data.sql` 用 INSERT IGNORE，可重复执行
- 全库不建外键，完整性由 Service 保证
- 菜单：`sys_menu.type` 0目录/1菜单/2按钮；导航只渲染 type IN (0,1)
- 权限标识细粒度：`sys:user`/`sys:role`/`sys:menu`
- 所有脚本集中在 `scripts/`，改完执行 `05-backup-scripts.bat` 快照
- Windows `.bat` 保持纯 ASCII（中文+chcp 会导致 cmd 解析错位）

## 代码结构（2026-12-11 重构后，以此为准）
```
com.example.bookshare
├─ common（Result/ResultCode/BizException/RedisKeys + enums）
├─ config（Security/MybatisPlus/Redis/WebMvc）
├─ mapper（14）
├─ model/{entity,dto,vo}
├─ security（仅 LoginUser、SecurityUtils）
├─ service（7 接口）+ service/impl（7 实现）
├─ util（FileUtils）
└─ web/{controller,controller/admin,filter,handler}
```
- 规范：`docs/05-架构与开发规范.md`；Checkstyle 绑在 `validate`，违规即构建失败
- Service 必须接口 + impl；Controller 只依赖接口，不碰 Mapper
- 新增 VO 时 Mapper XML 的 `resultType` 要写 `com.example.bookshare.model.vo.XxxVO`

## 进度
- 129 条任务，已完成 36 条（27.9%）
- 已交付：环境/DB、工程骨架、认证与动态菜单、图书发布-上传-列表-详情-编辑-审核-下架-删除、分类管理
- 未实现（占位页）：看板、用户/角色/菜单、公告、借阅、书评管理、我的借阅/收藏/消息
- 待确认阻断项：Q-04（漂流状态编码）、Q-05（管理员能否申请借阅）
- 下一步：T-006 Git → 借阅模块（需先定 Q-04/Q-05）→ 后台账号体系与公告

## 开发坑（已验证）
- Boot 2.7.18 的 MySQL 驱动坐标是 `com.mysql:mysql-connector-j`
- Maven 直连中央仓库报 `handshake_failure`，需用 `~/.m2/settings.xml` 阿里云镜像
- Thymeleaf `th:each` 与 `th:replace` 不能写在同一标签，须外层循环 + 内层替换
- `#fields` 只能在 `th:object` 表单内使用
- `@RestController` 的异常需单独按类型分流，不能只靠 `X-Requested-With`
- 动态菜单必须走 `sys_role_menu`，管理员也不做例外

## 已知文档缺陷
- `docs/03` §5.4 的 BCrypt 哈希不匹配 `123456`，已替换（见 docs/04 附录 D）
- `docs/03` 上传路径、菜单 perms 与业务分析存在不一致，已按 D-03、D-06 统一
