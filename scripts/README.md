# 运维脚本说明

本目录存放本项目的本地运维脚本与联调验证脚本。日常开发以 Docker 为准（`docker/docker-compose.yml`），`.bat` 仅作 Windows 本地无容器时的备用入口。

## 文件清单

| 脚本 | 用途 | 是否修改系统状态 |
|---|---|---|
| `00-env.bat` | 统一环境变量（JDK/MySQL/Redis/上传目录），被其他脚本 `call` | 否 |
| `01-start-redis.bat` | 后台启动 Redis（读取 `redis.windows.conf`） | 是（启动进程） |
| `02-stop-redis.bat` | 关闭 Redis（`shutdown nosave`） | 是 |
| `03-init-db.bat` | 执行 `sql/schema.sql` + `sql/data.sql` 并校验 | 是（**会重建库表**） |
| `04-check-env.bat` | 环境自检：JDK/Maven/MySQL/Redis/端口/上传目录 | 否 |
| `05-backup-scripts.bat` | 把本目录快照到 `_backup/<时间戳>/` 并生成清单 | 是（写文件） |
| `verify-regression.ps1` | 全量冒烟回归：首页、登录、列表、详情、后台入口 | 否 |
| `verify-auth-lock.ps1` | 记住我、退出、登录失败锁定（T-406/T-407） | 是（写入 Redis 计数键，结束时清理） |
| `verify-borrow-flow.ps1` | 借阅与漂流主链路（申请、审批、归还、签收） | 是（造借阅记录，结束后清理） |
| `verify-admin-flow.ps1` | 后台用户、角色、菜单与权限 | 是（造账号与角色，结束后清理） |
| `verify-favorite-flow.ps1` | 收藏、书评、留言 | 是（造互动数据，结束后清理） |
| `verify-review-flow.ps1` | 书评唯一性、留言与浏览量 | 是（造互动数据，结束后清理） |
| `verify-cache.ps1` | 详情/列表/首页/未读缓存与热门榜 | 是（写缓存键，结束后清理） |
| `verify-dashboard.ps1` | 5 个图表接口与看板页面 | 否 |
| `verify-mq-flow.ps1` | MQ 拓扑、通知、幂等、延迟队列与逾期消费 | 是（投递消息、造借阅记录） |
| `verify-overdue-scan.ps1` | 逾期兜底扫描与通知幂等（T-713） | 是（临时改扫描 cron 并造逾期记录） |
| `verify-dead-letter.ps1` | 死信入队、保留与监控告警（T-906） | 是（投递非法消息，结束后清空死信队列） |

## 使用顺序（新机器）

```bat
cd /d <项目目录>\scripts
04-check-env.bat        :: 先看缺什么
01-start-redis.bat      :: 起 Redis
03-init-db.bat          :: 建库建表（会清空 book_share）
05-backup-scripts.bat   :: 脚本快照
```

使用 Docker 时改为：

```powershell
mvn -q -DskipTests package
docker compose -p book-share -f docker/docker-compose.yml up -d --build
pwsh -File scripts/verify-regression.ps1
```

## 关键约定

- **JDK 锁定 11**：`00-env.bat` 把 `%JAVA_HOME%\bin` 前置到 PATH，避免默认的 JDK 21 抢先命中。
- **MySQL**：`root / 123456`，库名 `book_share`。口令明文写在 `00-env.bat`，仅限课程机房环境；迁 Docker 时改用 `.env` 注入。
- **Redis**：`D:\Siborne\redis`，端口 6379，无密码，配置文件 `redis.windows.conf`。
- **上传目录**：`D:\Siborne\upload\book`（项目外，避免 `mvn clean` 或重新打包时被删）。
- **RabbitMQ**：由 compose 的 `bookshare-rabbitmq` 提供（3.12，guest/guest，管理台 15672）；拓扑在 `config.RabbitConfig` 声明，缺失 broker 时生产者降级记日志、不阻断主链路。
- **验证脚本**：统一 `pwsh -File scripts\verify-*.ps1`；含中文字面量的脚本必须保存为 UTF-8 带 BOM。

## 注意

`sql/schema.sql` 是**破坏性重建**（先 DROP 再 CREATE）。只应在初始化或重置演示数据时执行，生产环境改用增量迁移脚本。
