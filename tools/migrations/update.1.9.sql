-- ==== update.1.9: Unique keys for usernames and voucher history ====
-- Closes two races: two registrations of the same name at the same moment (website and/or hotel) and the same user
-- redeeming a voucher twice at the same moment (website and hotel purse). users.username uses the table collation
-- (case-insensitive, like every name lookup of the server), so "Alice" and "alice" count as the same name.
--
-- If this migration fails with "Duplicate entry", the hotel already has such duplicates. Nothing is deleted: the
-- failing ALTER changes nothing (an index added by an earlier statement stays, which is harmless). Find them with:
--   SELECT username, COUNT(*), GROUP_CONCAT(id) FROM users GROUP BY username HAVING COUNT(*) > 1;
--   SELECT voucher_code, user_id, COUNT(*) FROM vouchers_history GROUP BY voucher_code, user_id HAVING COUNT(*) > 1;
-- then rename the extra accounts (UPDATE users SET username = ... WHERE id = ...) and delete the extra history rows
-- of each voucher/user pair (keep one), and run this file again.
ALTER TABLE `users` ADD UNIQUE INDEX IF NOT EXISTS `username` (`username`);
ALTER TABLE `vouchers_history` ADD UNIQUE INDEX IF NOT EXISTS `voucher_code_user_id` (`voucher_code`, `user_id`);
