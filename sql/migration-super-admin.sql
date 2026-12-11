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

-- 默认 admin 只保留超级管理员身份，避免角色下拉出现多选歧义
DELETE FROM sys_user_role WHERE user_id = 1 AND role_id <> 3;
INSERT IGNORE INTO sys_user_role (user_id, role_id) VALUES (1, 3);
