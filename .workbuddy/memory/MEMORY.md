# 项目长期记忆

## 项目
- 名称：阅渡 · 图书漂流共享系统（`book-share`，品牌字「渡」），路径 `S:\Sto-box\700-project\book-share-system`
- 远端：`https://github.com/Siborne/easy-book-share-system.git`，分支 `main`，MIT 许可
- 定位：课程设计，单体分层 + Thymeleaf；文档见 `docs/01~05`，进度以 `docs/04` 为准
- 代码状态：主链路已落地，阶段 9 消息链路、阶段 10 缓存与图表均已联调通过

## 环境（2026-12-11 实测，Docker 统一）
- JDK 11 编译；Maven 3.8.x；Checkstyle 绑在 `validate`
- 全部依赖由 `docker/docker-compose.yml` 提供，项目名 `book-share`：
  - `bookshare-mysql` MySQL 8.0，`root/123456`，库 `book_share`，3306
  - `bookshare-redis` Redis 7，6379，无密码
  - `bookshare-rabbitmq` RabbitMQ 3.12，`guest/guest`，5672 / 管理台 15672
  - `bookshare-app` 应用，8080，上传目录挂载为 `/app/upload/book`
- 启动：先 `mvn -q -DskipTests package`，再 `docker compose -p book-share -f docker/docker-compose.yml up -d --build app`
  （Dockerfile 直接 COPY `target/book-share-1.0.0.jar`，不先打包会跑旧代码）
- 逾期演示：`BORROW_DEMO_DUE_MINUTES=1` 仅临时开启，默认空走图书借阅天数（Q-14）

## 约定
- `sql/schema.sql` 是破坏性重建（DROP+CREATE）；`sql/data.sql` 用 INSERT IGNORE，可重复执行
- 全库不建外键，完整性由 Service 保证
- 菜单：`sys_menu.type` 0目录/1菜单/2按钮；导航只渲染 type IN (0,1)
- 权限标识细粒度：`sys:user`/`sys:role`/`sys:menu`
- 验证脚本集中在 `scripts/`，统一 `pwsh -File scripts\verify-*.ps1`
- 含中文字面量的 `.ps1` 必须 UTF-8 带 BOM，否则 PowerShell 5.1 解析报错
- 危险操作用 `form[data-confirm]` + `layout/base :: confirmDialog`，禁止 `onsubmit=confirm()`；需要填原因用 `data-confirm-extra`
- 角色含 `ROLE_SUPER_ADMIN`，默认 admin(id=1) 归属它；用户角色是单选下拉（`primaryRoleId`），管理员可发布图书
- 图书广场默认 `size=15`，`view=card|list`；首页热门 5 本、最新 10 本，公告自动轮播
- 后台标题下不放说明性 `p.muted`

## 代码结构（2026-12-11 重构后，以此为准）
```
com.example.bookshare
├─ common（Result/ResultCode/BizException/RedisKeys + enums）
├─ config（Security/MybatisPlus/Redis/WebMvc/Cache/Rabbit）
├─ controller（含 controller/admin）
├─ filter（CaptchaFilter、LoginLockFilter）
├─ handler（异常与登录成功/失败）
├─ mapper
├─ model/{entity,dto,vo}
├─ mq（生产者、消费者、消息信封）
├─ security（LoginUser、SecurityUtils、LoginAttemptService）
├─ service（接口）+ service/impl（实现）
├─ task（浏览量回写、热门榜校正、逾期扫描、死信监控）
├─ util（FileUtils）
```
- 表现层不设 `web` 聚合包：Google Java Style 只约束包名格式，不要求该包；已按此重构并回归
- 后台页面统一 `body.admin-layout` + `layout/base :: adminNav` 的左侧导航，菜单取 `session.menus`，窄屏折叠为顶部横向
- 前端视觉按项目级技能 `.agents/skills/apple-design` 重构：语义色、系统字体栈、分组背景、自动暗色，对比度 ≥ 4.5:1
- 规范：`docs/05-架构与开发规范.md`；Checkstyle 绑在 `validate`，违规即构建失败
- Service 必须接口 + impl；Controller 只依赖接口，不碰 Mapper
- 新增 VO 时 Mapper XML 的 `resultType` 要写 `com.example.bookshare.model.vo.XxxVO`

## 进度
- 129 条任务，唯一进度来源 `docs/04-开发计划与任务清单.md`
- 已交付：环境/DB、骨架、认证与动态菜单、图书全链路、分类/公告、后台账号体系、借阅与漂流、收藏书评、MQ 通知、数据看板
- 已通过的联调脚本（2026-12-11 21:00 复跑）：`verify-regression.ps1`（56 项冒烟）、
  `verify-admin-flow.ps1`（31 项）、`verify-borrow-flow.ps1`（26 项）、`verify-favorite-flow.ps1`（11 项）、
  `verify-review-flow.ps1`（35 项）、`verify-mq-flow.ps1`（34 项）、`verify-dashboard.ps1`（25 项）、
  `verify-cache.ps1`（29 项）、`verify-auth-lock.ps1`（18 项）、`verify-overdue-scan.ps1`（6 项）、
  `verify-dead-letter.ps1`（5 项）
- 当前 88/129（68.2%）；阶段 0~10 除 T-001、T-101~T-106、T-108、T-201、T-204~T-210、T-610、T-611 外均已勾选
- 已知坑：`BookListVO` 原先没有 `description`，列表视图引用会 500；已在 VO 与 `BookMapper.xml` 的 `selectBookPage` / `selectHotByIds` 补 `b.description`
- 演示数据：`sql/data-demo.sql`（28 本书 + 借阅/收藏/书评/留言/站内信），封面在 `static/img/covers/c01~c24.jpg`，库中存 `/img/covers/cXX.jpg`
- 未完成：阶段 11 测试（T-1101~T-1113）、阶段 12 交付（T-1201~T-1210）
- 下一步：单测与安全/性能验证 → 部署手册、README、验收材料

## 开发坑（已验证）
- Boot 2.7.18 的 MySQL 驱动坐标是 `com.mysql:mysql-connector-j`
- Maven 直连中央仓库报 `handshake_failure`，需用 `~/.m2/settings.xml` 阿里云镜像
- Thymeleaf `th:each` 与 `th:replace` 不能写在同一标签，须外层循环 + 内层替换
- `#fields` 只能在 `th:object` 表单内使用
- `@RestController` 的异常需单独按类型分流，不能只靠 `X-Requested-With`
- 动态菜单必须走 `sys_role_menu`，管理员也不做例外
- PowerShell 5.1：curl 响应体先落文件再按 UTF-8 读；中文表单值用 `--data-urlencode name@file`
- 延迟队列用消息级 TTL + 死信转发，未装 delayed-message 插件；验证逾期直接向 `book.delay` 投 5 秒 TTL 消息
- 同一路由不能同时存在占位控制器与真实控制器，Spring 启动即报映射冲突
- 死信队列只监控不消费：`DeadLetterMonitorTask` 读深度写错误日志，消息保留供管理台/Shovel 重放；`default-requeue-rejected: false` 保证异常不重回原队列
- `verify-mq-flow.ps1` 的浏览量断言必须按 `type='VIEW'` 统计，否则异步借阅通知会干扰 `message_log` 总数
- 定时任务间隔都可用环境变量覆盖（`BOOK_VIEW_SYNC_*`、`BOOK_HOT_SYNC_*`、`BORROW_OVERDUE_SCAN_CRON`、`BOOK_DEAD_MONITOR_*`），验证脚本临时调短后必须恢复默认并重建 app
- 演示封面不要放上传目录：容器重建后卷外的 `/app/upload/book` 内容会丢，`/img/covers/*` 走 classpath 静态资源才稳定
- `data-demo.sql` 末尾会把 2001~2028 的 `create_time` 平移到执行时刻附近，否则旧回归数据会盖住首页“最新上架”
- 列表缩略图不能把 `class="thumb"` 和 `th:replace` 写在同一个 `div`：`th:replace` 会替换宿主元素，必须外层 `thumb` + 内层 `th:replace`
- 未读数以库为准，Redis 只写穿；`markRead`/`markAllRead` 直接删 `msg:unread:*` 键，SQL 清理数据后红点会自愈
- 跑完 `verify-*.ps1` 用 `sql/cleanup-test-data.sql` 清测试账号与图书；测试脚本发布图书已统一带 `/img/covers/c01.jpg`
- 后台增删改统一 `<dialog class="admin-dialog">` + `static/js/admin-dialog.js`：右上角新增按钮，行内编辑按钮带 `data-dialog-open` 和 `data-*`，新增/编辑复用同一表单
- 角色弹窗编辑同时保存资料与菜单：`data-edit-action` 指向 `/admin/role/menus/{id}`，新增仍走 `/admin/role/save`
- 分页基地址一律用 `common.PageQuery`（`PageQuery.of(path).add(...).build()`），空筛选返回不带 `?` 的合法路径，模板 `fragments/pager.html` 再追加 `page`；禁止控制器或模板手拼 `&page=`，否则会生成 `/admin/borrow&page=2` 直接 404
- `MybatisPlusConfig` 的 `PaginationInnerInterceptor` 已开启 `setOverflow(true)`：`page` 超过总页数会回落到第一页；所有接收 `page/size` 的入口仍要做 `page>=1`、`size>=1` 兜底，避免负值触发分页插件异常
- landing 的界面区块是横向滑动截图带（`.shots` 横向 flex + `scroll-snap` + `.shot` 固定高度 `object-fit: cover`），不是纵向堆叠；1440 宽可见约 2.5 张、390 宽可见约 1.5 张，整页 `scrollWidth` 不得超出视口
- 看板是后台首页（`/admin/dashboard`），2×2 图表 + `chart/overview` 概览数字；侧栏顺序按使用频率：看板、图书、借阅、书评、分类、公告、系统

## 已知文档缺陷
- `docs/03` §5.4 的 BCrypt 哈希不匹配 `123456`，已替换（见 docs/04 附录 D）
- `docs/03` 上传路径、菜单 perms 与业务分析存在不一致，已按 D-03、D-06 统一
