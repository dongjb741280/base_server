ALTER TABLE `crm_call_record`
  ADD COLUMN `follow_up_status` varchar(32) NOT NULL DEFAULT 'pending' COMMENT 'pending/processing/completed/failed' AFTER `cdr_json`,
  ADD COLUMN `follow_up_user_id` bigint DEFAULT NULL COMMENT 'CRM 回访负责人用户 ID' AFTER `follow_up_status`,
  ADD COLUMN `transcript_status` varchar(32) NOT NULL DEFAULT 'pending' COMMENT 'pending/processing/completed/failed' AFTER `follow_up_user_id`,
  ADD COLUMN `transcript` longtext COMMENT 'AI 通话转写文本' AFTER `transcript_status`,
  ADD COLUMN `summary_status` varchar(32) NOT NULL DEFAULT 'pending' COMMENT 'pending/processing/completed/failed' AFTER `transcript`,
  ADD COLUMN `summary` text COMMENT 'AI 通话摘要' AFTER `summary_status`,
  ADD KEY `idx_crm_call_follow_up` (`tenant_id`, `follow_up_user_id`, `follow_up_status`);

