-- ============================================================
-- 图书漂流与借阅共享系统 - 建表脚本
-- 数据库：book_share　｜　MySQL 8.0　｜　字符集 utf8mb4
-- 说明：
--   1. 本脚本为「破坏性重建」：先 DROP 再 CREATE，重复执行结果确定。
--      已有数据的环境请勿直接执行，改用增量迁移脚本。
--   2. 不使用外键约束，关联完整性由应用层保证（与 docs/03 §5 一致）。
--   3. 逻辑删除统一用 deleted TINYINT(0/1)，MyBatis-Plus 全局配置。
-- ============================================================

CREATE DATABASE IF NOT EXISTS book_share
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_general_ci;

USE book_share;

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

DROP TABLE IF EXISTS upload_file;
DROP TABLE IF EXISTS message_log;
DROP TABLE IF EXISTS notice;
DROP TABLE IF EXISTS book_message;
DROP TABLE IF EXISTS favorite;
DROP TABLE IF EXISTS book_review;
DROP TABLE IF EXISTS borrow_record;
DROP TABLE IF EXISTS book;
DROP TABLE IF EXISTS book_category;
DROP TABLE IF EXISTS sys_role_menu;
DROP TABLE IF EXISTS sys_menu;
DROP TABLE IF EXISTS sys_user_role;
DROP TABLE IF EXISTS sys_role;
DROP TABLE IF EXISTS sys_user;

-- 1. 用户
CREATE TABLE sys_user (
  id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
  username    VARCHAR(50)  NOT NULL COMMENT '登录名',
  password    VARCHAR(100) NOT NULL COMMENT 'BCrypt 密文',
  nickname    VARCHAR(50)  DEFAULT NULL COMMENT '昵称',
  avatar_path VARCHAR(255) DEFAULT NULL COMMENT '头像相对路径',
  email       VARCHAR(100) DEFAULT NULL,
  phone       VARCHAR(20)  DEFAULT NULL,
  status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1启用 0禁用',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted     TINYINT      NOT NULL DEFAULT 0 COMMENT '1已删除',
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户';

-- 2. 角色
CREATE TABLE sys_role (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  role_name   VARCHAR(50) NOT NULL COMMENT '角色名称',
  role_code   VARCHAR(50) NOT NULL COMMENT 'ROLE_USER/ROLE_ADMIN/ROLE_SUPER_ADMIN',
  remark      VARCHAR(200) DEFAULT NULL,
  status      TINYINT     NOT NULL DEFAULT 1,
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_code (role_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色';

-- 3. 用户-角色
CREATE TABLE sys_user_role (
  id      BIGINT NOT NULL AUTO_INCREMENT,
  user_id BIGINT NOT NULL,
  role_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_role (user_id, role_id),
  KEY idx_role_id (role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='用户角色关联';

-- 4. 菜单/权限（0目录 1菜单 2按钮）
CREATE TABLE sys_menu (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  parent_id   BIGINT      NOT NULL DEFAULT 0 COMMENT '0为根',
  menu_name   VARCHAR(50) NOT NULL,
  path        VARCHAR(200) DEFAULT NULL COMMENT '路由',
  perms       VARCHAR(100) DEFAULT NULL COMMENT '权限标识，如 book:audit',
  type        TINYINT     NOT NULL DEFAULT 1 COMMENT '0目录 1菜单 2按钮',
  icon        VARCHAR(50) DEFAULT NULL,
  sort        INT         NOT NULL DEFAULT 0,
  status      TINYINT     NOT NULL DEFAULT 1,
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_parent (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='菜单权限';

-- 5. 角色-菜单
CREATE TABLE sys_role_menu (
  id      BIGINT NOT NULL AUTO_INCREMENT,
  role_id BIGINT NOT NULL,
  menu_id BIGINT NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_menu (role_id, menu_id),
  KEY idx_menu_id (menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='角色菜单关联';

-- 6. 图书分类
CREATE TABLE book_category (
  id          BIGINT      NOT NULL AUTO_INCREMENT,
  name        VARCHAR(50) NOT NULL,
  sort        INT         NOT NULL DEFAULT 0,
  status      TINYINT     NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='图书分类';

-- 7. 图书
CREATE TABLE book (
  id             BIGINT       NOT NULL AUTO_INCREMENT,
  owner_id       BIGINT       NOT NULL COMMENT '所有者',
  category_id    BIGINT       NOT NULL,
  title          VARCHAR(100) NOT NULL,
  author         VARCHAR(100) DEFAULT NULL,
  isbn           VARCHAR(20)  DEFAULT NULL,
  cover_path     VARCHAR(255) DEFAULT NULL COMMENT '/upload/book/xxx.jpg',
  description    VARCHAR(2000) DEFAULT NULL,
  mode           TINYINT      NOT NULL DEFAULT 1 COMMENT '1借阅 2漂流',
  status         TINYINT      NOT NULL DEFAULT 0 COMMENT '0待审核 1可借 2已借出/漂流中 3下架 4拒绝',
  borrow_days    INT          NOT NULL DEFAULT 30 COMMENT '可借天数',
  audit_remark   VARCHAR(200) DEFAULT NULL,
  view_count     INT          NOT NULL DEFAULT 0,
  favorite_count INT          NOT NULL DEFAULT 0,
  create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted        TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_owner (owner_id),
  KEY idx_category_status (category_id, status),
  KEY idx_title (title),
  KEY idx_status_create (status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='图书';

-- 8. 借阅/漂流记录
CREATE TABLE borrow_record (
  id                BIGINT      NOT NULL AUTO_INCREMENT,
  book_id           BIGINT      NOT NULL,
  owner_id          BIGINT      NOT NULL COMMENT '冗余，便于按所有者查询与鉴权',
  borrower_id       BIGINT      NOT NULL,
  mode              TINYINT     NOT NULL DEFAULT 1 COMMENT '1借阅 2漂流',
  status            TINYINT     NOT NULL DEFAULT 0 COMMENT '0待审核 1借出中 2待确认归还 3已完成 4已拒绝 5已取消 6已逾期',
  apply_remark      VARCHAR(200) DEFAULT NULL,
  audit_remark      VARCHAR(200) DEFAULT NULL,
  apply_time        DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  approve_time      DATETIME    DEFAULT NULL,
  due_time          DATETIME    DEFAULT NULL COMMENT '应还时间，漂流为空',
  return_apply_time DATETIME    DEFAULT NULL,
  return_time       DATETIME    DEFAULT NULL,
  overdue_flag      TINYINT     NOT NULL DEFAULT 0,
  create_time       DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time       DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted           TINYINT     NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_book_status (book_id, status),
  KEY idx_borrower (borrower_id, status),
  KEY idx_owner_status (owner_id, status),
  KEY idx_due (status, due_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='借阅漂流记录';

-- 9. 书评
CREATE TABLE book_review (
  id               BIGINT       NOT NULL AUTO_INCREMENT,
  book_id          BIGINT       NOT NULL,
  borrow_record_id BIGINT       NOT NULL,
  user_id          BIGINT       NOT NULL,
  rating           TINYINT      NOT NULL COMMENT '1-5',
  content          VARCHAR(500) DEFAULT NULL,
  status           TINYINT      NOT NULL DEFAULT 1 COMMENT '1正常 0隐藏',
  create_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted          TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  UNIQUE KEY uk_record_user (borrow_record_id, user_id),
  KEY idx_book (book_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='书评';

-- 10. 收藏（关系表，不做逻辑删除）
CREATE TABLE favorite (
  id          BIGINT   NOT NULL AUTO_INCREMENT,
  user_id     BIGINT   NOT NULL,
  book_id     BIGINT   NOT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_user_book (user_id, book_id),
  KEY idx_book (book_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='收藏';

-- 11. 图书留言
CREATE TABLE book_message (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  book_id     BIGINT       NOT NULL,
  user_id     BIGINT       NOT NULL,
  content     VARCHAR(200) NOT NULL,
  status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1正常 0隐藏',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  deleted     TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_book_time (book_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='图书留言';

-- 12. 公告
CREATE TABLE notice (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  title       VARCHAR(100) NOT NULL,
  content     TEXT,
  admin_id    BIGINT       NOT NULL,
  top_flag    TINYINT      NOT NULL DEFAULT 0 COMMENT '1置顶',
  status      TINYINT      NOT NULL DEFAULT 1 COMMENT '1发布 0下线',
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  deleted     TINYINT      NOT NULL DEFAULT 0,
  PRIMARY KEY (id),
  KEY idx_status_top (status, top_flag, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='公告';

-- 13. 站内信（兼 MQ 消费幂等表）
CREATE TABLE message_log (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  message_id  VARCHAR(64)  NOT NULL COMMENT 'MQ 消息ID，唯一',
  user_id     BIGINT       NOT NULL,
  type        VARCHAR(32)  NOT NULL COMMENT 'BORROW_APPLY/BORROW_AUDIT/OVERDUE/SYSTEM',
  biz_id      BIGINT       DEFAULT NULL COMMENT '业务ID，如 recordId',
  title       VARCHAR(100) NOT NULL,
  content     VARCHAR(500) DEFAULT NULL,
  read_flag   TINYINT      NOT NULL DEFAULT 0,
  create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_message_id (message_id),
  KEY idx_user_read (user_id, read_flag, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='站内信/消息记录';

-- 14. 上传文件（用于孤儿文件清理）
CREATE TABLE upload_file (
  id            BIGINT       NOT NULL AUTO_INCREMENT,
  user_id       BIGINT       NOT NULL,
  biz_type      VARCHAR(32)  NOT NULL COMMENT 'BOOK_COVER/AVATAR',
  original_name VARCHAR(200) DEFAULT NULL,
  store_name    VARCHAR(100) NOT NULL COMMENT 'UUID 文件名',
  path          VARCHAR(255) NOT NULL,
  size          BIGINT       DEFAULT 0,
  mime          VARCHAR(100) DEFAULT NULL,
  create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='上传文件';

SET FOREIGN_KEY_CHECKS = 1;
