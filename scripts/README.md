# 运维脚本说明

本目录存放本项目在 **Windows 机房环境**下用到的全部脚本。换机器、迁移 Docker 前请先执行 `05-backup-scripts.bat` 做快照。

## 文件清单

| 脚本 | 用途 | 是否修改系统状态 |
|---|---|---|
| `00-env.bat` | 统一环境变量（JDK/MySQL/Redis/上传目录），被其他脚本 `call` | 否 |
| `01-start-redis.bat` | 后台启动 Redis（读取 `redis.windows.conf`） | 是（启动进程） |
| `02-stop-redis.bat` | 关闭 Redis（`shutdown nosave`） | 是 |
| `03-init-db.bat` | 执行 `sql/schema.sql` + `sql/data.sql` 并校验 | 是（**会重建库表**） |
| `04-check-env.bat` | 环境自检：JDK/Maven/MySQL/Redis/端口/上传目录 | 否 |
| `05-backup-scripts.bat` | 把本目录快照到 `_backup/<时间戳>/` 并生成清单 | 是（写文件） |

## 使用顺序（新机器）

```bat
cd /d D:\Siborne\book-drifting-sharing-system\scripts
04-check-env.bat        :: 先看缺什么
01-start-redis.bat      :: 起 Redis
03-init-db.bat          :: 建库建表（会清空 book_share）
05-backup-scripts.bat   :: 脚本快照
```

## 关键约定

- **JDK 锁定 11**：`00-env.bat` 把 `%JAVA_HOME%\bin` 前置到 PATH，避免默认的 JDK 21 抢先命中。
- **MySQL**：`root / 123456`，库名 `book_share`。口令明文写在 `00-env.bat`，仅限课程机房环境；迁 Docker 时改用 `.env` 注入。
- **Redis**：`D:\Siborne\redis`，端口 6379，无密码，配置文件 `redis.windows.conf`。
- **上传目录**：`D:\Siborne\upload\book`（项目外，避免 `mvn clean` 或重新打包时被删）。
- **RabbitMQ**：本期不启用；应用若引入 `spring-boot-starter-amqp`，必须加 `mq` profile 开关，缺失 broker 时不得阻塞启动。

## 注意

`sql/schema.sql` 是**破坏性重建**（先 DROP 再 CREATE）。只应在初始化或重置演示数据时执行，生产环境改用增量迁移脚本。
