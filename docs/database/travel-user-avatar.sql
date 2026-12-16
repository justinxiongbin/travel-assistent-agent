-- 仅供已建库且 travel_user 缺少 avatar 列时升级。新版 business-schema.sql 已包含此列，不要重复执行。
-- 先核对目标库、备份和 SHOW COLUMNS FROM travel_user LIKE 'avatar' 的空结果。
ALTER TABLE `travel_user`
    ADD COLUMN `avatar` BLOB NULL COMMENT '注册头像：128×128 JPEG 缩略图，历史账号可为空' AFTER `nickname`;
