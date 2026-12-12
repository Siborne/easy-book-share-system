# 阅渡 · 图书漂流共享系统

[![CI](https://github.com/Siborne/easy-book-share-system/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Siborne/easy-book-share-system/actions/workflows/ci.yml)

阅渡是一个面向校园与社区的图书漂流与借阅共享系统。用户发布闲置图书并选择「借阅」或「漂流」模式，其他读者提交申请，书主确认后完成借出或传递；管理员负责图书审核、借阅监管与平台运营，形成发布、审核、借阅、归还、评价的完整闭环。

项目使用 Spring Boot 2.7 与 Thymeleaf 服务端渲染，MySQL 保存业务数据，Redis 承载热点缓存与浏览量计数，RabbitMQ 处理站内信、延迟提醒与异步落库。

## 界面预览

<p align="center">
  <img src="docs/screenshots/home.png" width="32%" alt="首页：公告轮播与最新上架">
  <img src="docs/screenshots/plaza-card.png" width="32%" alt="图书广场卡片视图">
  <img src="docs/screenshots/plaza-list.png" width="32%" alt="图书广场列表视图">
</p>
<p align="center">
  <img src="docs/screenshots/detail.png" width="32%" alt="图书详情与借阅申请">
  <img src="docs/screenshots/my-borrows.png" width="32%" alt="我的借阅">
  <img src="docs/screenshots/received-borrows.png" width="32%" alt="收到的申请">
</p>
<p align="center">
  <img src="docs/screenshots/admin-dashboard.png" width="32%" alt="后台数据看板">
  <img src="docs/screenshots/admin-borrow.png" width="32%" alt="后台借阅监管">
  <img src="docs/screenshots/admin-confirm.png" width="32%" alt="危险操作二次确认弹窗">
</p>
<p align="center">
  <img src="docs/screenshots/admin-user.png" width="32%" alt="后台用户管理悬浮窗">
  <img src="docs/screenshots/admin-role.png" width="32%" alt="后台角色管理">
  <img src="docs/screenshots/admin-notice.png" width="32%" alt="后台公告管理">
</p>

## 功能

- **图书发布与审核**：填写书目信息、上传封面，选择借阅或漂流；管理员审核通过后上架。
- **借阅与漂流**：借阅申请、书主确认、应还日期、归还确认；漂流申请、签收与继续传递。
- **收藏、书评与留言**：收藏图书，完成借阅后评分与书评，详情页留言互动。
- **站内信与 MQ 通知**：申请、审核、到期、逾期等节点写入站内信；RabbitMQ 负责异步通知与延迟消息。
- **后台看板**：分类占比、月度借还趋势、热门图书、图书与借阅状态分布。
- **运营管理**：用户、角色、菜单、公告、分类、书评留言与借阅监管。

静态介绍页位于 `landing/`，内含真实书封与图书广场、详情页截图，可直接打开 `landing/index.html`。仓库启用 GitHub Pages（Source 选择 GitHub Actions）后，`landing/**` 的变更会自动部署。

## 技术栈

| 层次 | 技术 |
|---|---|
| 语言与运行时 | Java 11 |
| 应用框架 | Spring Boot 2.7.18、Spring Security 5.7、Spring Validation |
| 视图 | Thymeleaf、ECharts |
| 持久化 | MyBatis-Plus 3.5.3.2、MySQL 8.0 |
| 缓存与消息 | Redis 7、RabbitMQ 3.12 |
| 构建与部署 | Maven、Docker Compose |

## 目录结构

```text
src/main/java/com/example/bookshare/
├─ controller/        前台与后台入口
├─ service/           业务接口与实现
├─ mapper/            MyBatis-Plus Mapper
├─ model/             entity / dto / vo
├─ config/            安全、缓存、RabbitMQ 等配置
├─ security/ filter/ handler/ mq/ task/ util/
src/main/resources/
├─ templates/         Thymeleaf 页面
├─ static/            CSS、JS 与演示封面
├─ mapper/            Mapper XML
└─ application*.yml
sql/                  建表与初始化数据
scripts/              联调与回归脚本
docker/               Dockerfile 与 compose
landing/              静态落地页
docs/                 需求、设计、开发台账与规范
```

## 快速开始

准备 JDK 11、Maven 3.8+ 与 Docker Desktop（Compose v2）。先在项目根目录打包，再启动 compose；`Dockerfile` 只复制 `target/book-share-1.0.0.jar`，跳过打包会构建失败或运行旧代码。

```powershell
mvn -q -DskipTests package
docker compose -p book-share -f docker/docker-compose.yml up -d --build
```

启动完成后访问 <http://localhost:8080>。首次启动会由 MySQL 容器执行 `sql/schema.sql` 与 `sql/data.sql` 初始化库表及演示数据；重置数据卷前请确认会清空现有数据。

| 账号 | 密码 | 角色 |
|---|---|---|
| `admin` | `123456` | 超级管理员 |
| `reader` | `123456` | 普通用户 |

RabbitMQ 管理台位于 <http://localhost:15672>，账号密码为 `guest / guest`。

## 验证脚本

应用与依赖服务启动后，在项目根目录运行验证脚本。脚本会写入测试数据并在结束时清理，执行前请确认连接的是本地演示库。

```powershell
pwsh -File scripts/verify-regression.ps1
```

| 脚本 | 覆盖范围 |
|---|---|
| `verify-regression.ps1` | 首页、登录、列表、详情与后台入口冒烟 |
| `verify-borrow-flow.ps1` | 借阅与漂流主链路 |
| `verify-favorite-flow.ps1` | 收藏、书评与留言 |
| `verify-review-flow.ps1` | 书评唯一性、留言与浏览量 |
| `verify-admin-flow.ps1` | 后台用户、角色、菜单与权限 |
| `verify-dashboard.ps1` | 看板页面与图表接口 |
| `verify-cache.ps1` | 详情、列表、首页、未读缓存与热门榜 |
| `verify-mq-flow.ps1` | MQ 拓扑、通知、幂等与延迟队列 |
| `verify-auth-lock.ps1` | 记住我、退出与登录失败锁定 |
| `verify-overdue-scan.ps1` | 逾期兜底扫描与通知幂等 |
| `verify-dead-letter.ps1` | 死信入队、保留与监控告警 |

脚本的环境要求、状态修改说明与清理方式见 `scripts/README.md`。

## 持续集成

- `.github/workflows/ci.yml`：推送或提交 PR 到 `main` 时，使用 Temurin 11 执行 Maven 打包与 Checkstyle，并上传可执行 jar。
- `.github/workflows/pages.yml`：`landing/**` 变更后构建并部署静态介绍页到 GitHub Pages。

## License

[MIT](LICENSE) © 2026 Siborne
