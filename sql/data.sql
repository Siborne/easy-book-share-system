-- ============================================================
-- 图书漂流与借阅共享系统 - 初始化数据
-- 依赖：先执行 schema.sql
-- 特性：使用 INSERT IGNORE + 固定主键，可重复执行；
--       已存在的行不会被覆盖（避免把改过的密码重置回初始值）。
--
-- 演示账号（仅课程环境使用，生产环境首次登录后必须改密）：
--   admin  / 123456   超级管理员（ROLE_SUPER_ADMIN）
--   reader / 123456   普通用户（ROLE_USER）
--
-- 密码哈希由 BCrypt(强度10) 现场生成并用 checkpw 验证通过。
-- 注意：docs/03-技术文档.md §5.4 中给出的哈希经实测【不能】匹配 123456，
--       本脚本已替换为可用哈希，差异记录见 docs/04 附录 D。
-- ============================================================

USE book_share;
SET NAMES utf8mb4;

-- ---------- 用户 ----------
INSERT IGNORE INTO sys_user (id, username, password, nickname, email, status) VALUES
 (1, 'admin',  '$2a$10$hxDatVrm27lehq/SYnbfD.h.JNUAXKbr0CFdqLZ8kk.NyEc6COGBK', '系统管理员', 'admin@book.local', 1),
 (2, 'reader', '$2a$10$hxDatVrm27lehq/SYnbfD.h.JNUAXKbr0CFdqLZ8kk.NyEc6COGBK', '示例读者',   'reader@book.local', 1);

-- ---------- 角色 ----------
INSERT IGNORE INTO sys_role (id, role_name, role_code, remark) VALUES
 (1, '普通用户', 'ROLE_USER',  '默认角色，参与借阅与漂流'),
 (2, '管理员',   'ROLE_ADMIN', '后台管理'),
 (3, '超级管理员', 'ROLE_SUPER_ADMIN', '系统内置最高权限，默认 admin 使用');

-- ---------- 用户-角色 ----------
INSERT IGNORE INTO sys_user_role (user_id, role_id) VALUES
 (1, 3),
 (2, 1);

-- ---------- 菜单/权限 ----------
-- type：0目录 1菜单 2按钮。构建导航菜单时必须过滤 type IN (0,1)，否则按钮会出现在侧边栏。
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, perms, type, icon, sort) VALUES
 -- 后台导航
 (6,  0,  '数据看板', '/admin/dashboard','chart:view',       1, 'chart',   1),
 (2,  0,  '图书管理', '/admin/books',    'book:audit',       1, 'book',    10),
 (5,  0,  '借阅监管', '/admin/borrow',   'borrow:manage',    1, 'swap',    20),
 (7,  0,  '书评留言', '/admin/review',   'review:delete',    1, 'comment', 30),
 (3,  0,  '分类管理', '/admin/category', 'category:manage',  1, 'tag',     40),
 (4,  0,  '公告管理', '/admin/notice',   'notice:manage',    1, 'notice',  50),
 (1,  0,  '系统管理', '/admin',          NULL,               0, 'setting', 60),
 (11, 1,  '用户管理', '/admin/user',     'sys:user',         1, 'user',    1),
 (12, 1,  '角色管理', '/admin/role',     'sys:role',         1, 'team',    2),
 (13, 1,  '菜单管理', '/admin/menu',     'sys:menu',         1, 'menu',    3),
 -- 前台按钮级权限（parent_id=0，靠 type=2 过滤，不参与导航渲染）
 (101, 0, '发布图书',  NULL, 'book:add',      2, NULL, 101),
 (102, 0, '编辑图书',  NULL, 'book:edit',     2, NULL, 102),
 (103, 0, '申请借阅',  NULL, 'borrow:apply',  2, NULL, 103),
 (104, 0, '收藏',      NULL, 'favorite:add',  2, NULL, 104),
 (105, 0, '发表书评',  NULL, 'review:add',    2, NULL, 105),
 (106, 7, '删除违规内容', NULL, 'review:delete', 2, NULL, 106);

-- ---------- 角色-菜单 ----------
-- ADMIN：全部导航 + 全部按钮
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
 (2, 1), (2, 11), (2, 12), (2, 13), (2, 2), (2, 3), (2, 4), (2, 5), (2, 6), (2, 7),
 (2, 101), (2, 102), (2, 103), (2, 104), (2, 105), (2, 106);

-- SUPER_ADMIN：与 ADMIN 相同的全部导航与按钮
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
 (3, 1), (3, 11), (3, 12), (3, 13), (3, 2), (3, 3), (3, 4), (3, 5), (3, 6), (3, 7),
 (3, 101), (3, 102), (3, 103), (3, 104), (3, 105), (3, 106);

-- USER：仅前台按钮权限，不含任何后台导航
INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
 (1, 101), (1, 102), (1, 103), (1, 104), (1, 105);

-- ---------- 图书分类 ----------
INSERT IGNORE INTO book_category (id, name, sort, status) VALUES
 (1, '文学小说',   1, 1),
 (2, '计算机技术', 2, 1),
 (3, '历史人文',   3, 1),
 (4, '经济管理',   4, 1),
 (5, '科普读物',   5, 1),
 (6, '教材教辅',   6, 1);

-- ---------- 公告 ----------
INSERT IGNORE INTO notice (id, title, content, admin_id, top_flag, status) VALUES
 (1, '欢迎使用阅渡 · 图书漂流共享系统',
     '本平台支持「借阅（有借有还）」与「漂流（无偿传递）」两种模式。发布图书需管理员审核通过后才会在前台展示，请如实填写图书信息。',
     1, 1, 1),
 (2, '图书发布与借阅规则说明',
     '1. 每人可发布多本图书，封面仅支持 jpg/jpeg/png，单张不超过 5MB。\n2. 借阅到期未归还将被标记逾期，请按时归还。\n3. 完成借阅后可对图书进行评价，每条借阅记录仅可评价一次。',
     1, 0, 1);
