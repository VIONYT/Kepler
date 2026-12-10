-- ==== update.1.10: Failed-login throttle in the database ====
-- Failed logins (website, housekeeping, password checks on the website and the hotel's password login) are counted
-- here instead of in memory, so the limits (5 per account and IP, 50 per account in 15 minutes) survive a restart
-- and hold across web processes. ip_address '' is the per-account counter; window_start is unix time. Expired rows
-- are deleted by the game server (every minute) and Kepler-Web (every 30 seconds).
CREATE TABLE IF NOT EXISTS `users_login_attempts` (
  `user_id` int(11) NOT NULL,
  `ip_address` varchar(256) NOT NULL,
  `attempts` int(11) NOT NULL,
  `window_start` int(11) NOT NULL,
  PRIMARY KEY (`user_id`, `ip_address`),
  KEY `window_start` (`window_start`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
