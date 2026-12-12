-- ============================================================
-- 迁移：新增超级管理员角色，并把默认 admin 提升为超级管理员
-- 可重复执行（INSERT IGNORE + 幂等 UPDATE）
-- ============================================================

USE book_share;
SET NAMES utf8mb4;

INSERT IGNORE INTO sys_role (id, role_name, role_code, remark) VALUES
 (3, '超级管理员', 'ROLE_SUPER_ADMIN', '系统内置最高权限，默认 admin 使用');

-- 超级管理员拥有与管理员一致的全部导航与按钮权限
INSERT IGNORE INTO sys_role_menu (role_id, menu_id)
SELECT 3, id FROM sys_menu;

-- 修复：早期脚本/界面编辑曾把按钮型菜单与超级管理员的按钮权限一起删掉，这里补齐 101~106
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, perms, type, icon, sort) VALUES
 (101, 0, '发布图书', NULL, 'book:add',      2, NULL, 101),
 (102, 0, '编辑图书', NULL, 'book:edit',     2, NULL, 102),
 (103, 0, '申请借阅', NULL, 'borrow:apply',  2, NULL, 103),
 (104, 0, '收藏',     NULL, 'favorite:add',  2, NULL, 104),
 (105, 0, '发表书评', NULL, 'review:add',    2, NULL, 105),
 (106, 7, '删除违规内容', NULL, 'review:delete', 2, NULL, 106);

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
 (1, 101), (1, 102), (1, 103), (1, 104), (1, 105),
 (2, 101), (2, 102), (2, 103), (2, 104), (2, 105), (2, 106),
 (3, 101), (3, 102), (3, 103), (3, 104), (3, 105), (3, 106);

-- 默认 admin 只保留超级管理员身份，避免角色下拉出现多选歧义
DELETE FROM sys_user_role WHERE user_id = 1 AND role_id <> 3;
INSERT IGNORE INTO sys_user_role (user_id, role_id) VALUES (1, 3);
