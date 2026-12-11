-- ============================================================
-- 清理联调脚本留下的测试数据
-- 用途：verify-*.ps1 每轮都会造账号、图书、借阅、收藏、书评与站内信，
--       跑多了会淹没演示数据。本脚本只删测试痕迹，不动 data.sql 与
--       data-demo.sql 的固定数据。
-- 可重复执行：没有匹配行时影响 0 行。
-- ============================================================

USE book_share;
SET NAMES utf8mb4;

-- 测试脚本创建的账号：tester*/u*/rv*/mq*/lock*/回归、缓存等前缀
DROP TABLE IF EXISTS tmp_test_user;
DROP TABLE IF EXISTS tmp_test_book;

CREATE TABLE tmp_test_user AS
SELECT id FROM sys_user
WHERE id NOT IN (1, 2, 1001, 1002, 1003, 1004)
  AND (username REGEXP '^(tester|u[0-9]|rv[0-9]|mq[0-9]|lock[0-9]|review|borrow|admin[0-9])'
       OR nickname LIKE '%测试%'
       OR nickname LIKE '%验证%');

-- 测试脚本创建的图书：标题含测试/验证/联调/回归/缓存等字样
CREATE TABLE tmp_test_book AS
SELECT id FROM book
WHERE id < 2001
  AND (title LIKE '%测试%' OR title LIKE '%验证%' OR title LIKE '%联调%'
       OR title LIKE '%回归%' OR title LIKE '%缓存%' OR title LIKE '%漂流测试%');

-- 依赖这些图书与账号的业务数据
DELETE FROM book_review
WHERE book_id IN (SELECT id FROM tmp_test_book)
   OR user_id IN (SELECT id FROM tmp_test_user)
   OR borrow_record_id IN (SELECT id FROM borrow_record
                           WHERE book_id IN (SELECT id FROM tmp_test_book)
                              OR borrower_id IN (SELECT id FROM tmp_test_user)
                              OR owner_id IN (SELECT id FROM tmp_test_user));

DELETE FROM book_message
WHERE book_id IN (SELECT id FROM tmp_test_book)
   OR user_id IN (SELECT id FROM tmp_test_user);

DELETE FROM favorite
WHERE book_id IN (SELECT id FROM tmp_test_book)
   OR user_id IN (SELECT id FROM tmp_test_user);

DELETE FROM borrow_record
WHERE book_id IN (SELECT id FROM tmp_test_book)
   OR borrower_id IN (SELECT id FROM tmp_test_user)
   OR owner_id IN (SELECT id FROM tmp_test_user);

DELETE FROM message_log
WHERE user_id IN (SELECT id FROM tmp_test_user)
   OR message_id LIKE 'test-%';

DELETE FROM book WHERE id IN (SELECT id FROM tmp_test_book);

DELETE FROM sys_user_role WHERE user_id IN (SELECT id FROM tmp_test_user);
DELETE FROM sys_user WHERE id IN (SELECT id FROM tmp_test_user);

-- 联调时改过的头像/封面指向不存在的文件，统一回退到默认封面
UPDATE book SET cover_path = '/img/covers/c01.jpg'
WHERE id BETWEEN 2001 AND 2028 AND (cover_path IS NULL OR cover_path = '');

UPDATE sys_user SET avatar_path = NULL
WHERE avatar_path LIKE '/upload/book/avatar-test%';

DROP TABLE tmp_test_book;
DROP TABLE tmp_test_user;

-- 未读数缓存可能与库不一致，清掉后由下一次读取重建
SELECT 'cleanup done' AS result,
       (SELECT COUNT(*) FROM book) AS books,
       (SELECT COUNT(*) FROM sys_user) AS users,
       (SELECT COUNT(*) FROM borrow_record) AS borrows;
