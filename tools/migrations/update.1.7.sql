-- ==== update.1.7: Badge manager ====
-- Badge manager: badges given on room entry (reload with RCON "refreshroombadges")
CREATE TABLE IF NOT EXISTS `rooms_entry_badges` (
  `room_id` int(11) NOT NULL,
  `badge` varchar(15) NOT NULL,
  PRIMARY KEY (`room_id`, `badge`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- ==== update.1.7: Achievements ====
-- Achievements: definitions (one row per level, badge = achievement + level, e.g. ACH_Login3) and user progress.
-- Only achievements the v14 server can trigger are seeded (no HC, tags, guides, student, email verification).
CREATE TABLE IF NOT EXISTS `achievements` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `achievement` varchar(64) NOT NULL,
  `level` int(11) NOT NULL DEFAULT 1,
  `reward_pixels` int(11) NOT NULL DEFAULT 0,
  `progress_needed` int(11) NOT NULL DEFAULT 1,
  `disabled` int(11) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

INSERT IGNORE INTO `achievements` (`id`, `achievement`, `level`, `reward_pixels`, `progress_needed`, `disabled`) VALUES
	(1, 'ACH_Motto', 1, 10, 1, 0),
	(2, 'ACH_AvatarLooks', 1, 50, 1, 0),
	(5, 'ACH_Graduate', 1, 20, 1, 0),
	(6, 'ACH_HappyHour', 1, 100, 1, 0),
	(10, 'ACH_Login', 1, 50, 5, 0),
	(11, 'ACH_Login', 2, 80, 8, 0),
	(12, 'ACH_Login', 3, 120, 15, 0),
	(13, 'ACH_Login', 4, 150, 28, 0),
	(14, 'ACH_Login', 5, 200, 35, 0),
	(15, 'ACH_Login', 6, 200, 60, 0),
	(16, 'ACH_Login', 7, 200, 70, 0),
	(17, 'ACH_Login', 8, 200, 80, 0),
	(18, 'ACH_Login', 9, 200, 90, 0),
	(19, 'ACH_Login', 10, 200, 100, 0),
	(20, 'ACH_RegistrationDuration', 1, 30, 3, 0),
	(21, 'ACH_RegistrationDuration', 2, 60, 21, 0),
	(22, 'ACH_RegistrationDuration', 3, 90, 56, 0),
	(23, 'ACH_RegistrationDuration', 4, 120, 112, 0),
	(24, 'ACH_RegistrationDuration', 5, 160, 168, 0),
	(25, 'ACH_RegistrationDuration', 6, 200, 365, 0),
	(26, 'ACH_RegistrationDuration', 7, 200, 730, 0),
	(27, 'ACH_RegistrationDuration', 8, 200, 1095, 0),
	(28, 'ACH_RegistrationDuration', 9, 200, 1461, 0),
	(29, 'ACH_RegistrationDuration', 10, 200, 1826, 0),
	(30, 'ACH_RoomEntry', 1, 10, 5, 0),
	(31, 'ACH_RoomEntry', 2, 10, 15, 0),
	(32, 'ACH_RoomEntry', 3, 15, 30, 0),
	(33, 'ACH_RoomEntry', 4, 15, 50, 0),
	(34, 'ACH_RoomEntry', 5, 15, 60, 0),
	(35, 'ACH_RoomEntry', 6, 20, 80, 0),
	(36, 'ACH_RoomEntry', 7, 20, 120, 0),
	(37, 'ACH_RoomEntry', 8, 30, 140, 0),
	(38, 'ACH_RoomEntry', 9, 30, 160, 0),
	(39, 'ACH_RoomEntry', 10, 40, 200, 0),
	(42, 'ACH_GamePlayed', 1, 10, 1, 0),
	(43, 'ACH_GamePlayed', 2, 30, 5, 0),
	(44, 'ACH_GamePlayed', 3, 50, 20, 0),
	(45, 'ACH_GamePlayed', 4, 80, 50, 0),
	(46, 'ACH_GamePlayed', 5, 100, 100, 0),
	(47, 'ACH_GamePlayed', 6, 120, 160, 0),
	(48, 'ACH_GamePlayed', 7, 160, 200, 0),
	(49, 'ACH_GamePlayed', 8, 220, 280, 0),
	(50, 'ACH_GamePlayed', 9, 280, 360, 0),
	(51, 'ACH_GamePlayed', 10, 340, 440, 0);

CREATE TABLE IF NOT EXISTS `users_achievements` (
  `achievement_id` int(11) NOT NULL,
  `user_id` int(11) NOT NULL,
  `progress` int(11) NOT NULL,
  PRIMARY KEY (`user_id`, `achievement_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- Different rooms each user has entered (ACH_RoomEntry)
CREATE TABLE IF NOT EXISTS `room_visits` (
  `room_id` int(11) NOT NULL,
  `user_id` int(11) NOT NULL DEFAULT 0,
  `visited_at` datetime NOT NULL DEFAULT current_timestamp(),
  UNIQUE KEY `room_id_user_id` (`room_id`, `user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- Achievement badge codes (e.g. ACH_RegistrationDuration10) are longer than 3 characters
ALTER TABLE `users_badges` MODIFY `badge` varchar(50) NOT NULL;
ALTER TABLE `users` MODIFY `badge` varchar(50) NOT NULL DEFAULT '';

-- ==== update.1.7: Voucher system v2 ====
-- Vouchers: allow_new_users = 0 blocks accounts registered today from redeeming the voucher
ALTER TABLE `vouchers` ADD COLUMN IF NOT EXISTS `allow_new_users` tinyint(1) NOT NULL DEFAULT 1 AFTER `is_single_use`;

-- ==== update.1.7: Tags ====
-- User tags (shown in the room info stand via "Show tags"), managed by the website. room_id/group_id are kept for CMS compatibility; the server only reads rows with both 0.
CREATE TABLE IF NOT EXISTS `users_tags` (
  `user_id` int(11) NOT NULL DEFAULT 0,
  `tag` varchar(20) NOT NULL,
  `room_id` int(11) NOT NULL DEFAULT 0,
  `group_id` int(11) NOT NULL DEFAULT 0,
  `created_at` datetime NOT NULL DEFAULT current_timestamp(),
  KEY `user_id` (`user_id`),
  KEY `room_id` (`room_id`),
  KEY `group_id` (`group_id`),
  KEY `tag` (`tag`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- ==== update.1.7: Groups ====
-- Groups are created and managed by the website. The server only reads them and shows the favourite group badge in rooms;
-- after changes the website sends RCON "refreshgroupperms" (userId), "refreshgroup" (groupId) or "groupdeleted" (groupId).
CREATE TABLE IF NOT EXISTS `groups_details` (
  `id` int(10) NOT NULL AUTO_INCREMENT,
  `name` varchar(45) NOT NULL,
  `description` mediumtext NOT NULL,
  `owner_id` int(10) NOT NULL,
  `room_id` int(10) NOT NULL DEFAULT 0,
  `badge` mediumtext NOT NULL DEFAULT 'b0503Xs09114s05013s05015',
  `recommended` int(1) NOT NULL DEFAULT 0,
  `background` varchar(255) NOT NULL DEFAULT 'bg_colour_08',
  `views` int(15) NOT NULL DEFAULT 0,
  `topics` smallint(1) NOT NULL DEFAULT 0,
  `group_type` tinyint(3) unsigned NOT NULL DEFAULT 0,
  `forum_type` tinyint(1) unsigned NOT NULL DEFAULT 0,
  `forum_premission` tinyint(1) unsigned NOT NULL DEFAULT 0,
  `alias` varchar(30) DEFAULT NULL,
  `created_at` datetime NOT NULL DEFAULT current_timestamp(),
  PRIMARY KEY (`id`),
  UNIQUE KEY `alias` (`alias`),
  KEY `owner_id` (`owner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- member_rank: 1 = member, 2 = administrator, 3 = owner (the owner needs no row)
CREATE TABLE IF NOT EXISTS `groups_memberships` (
  `user_id` int(10) NOT NULL,
  `group_id` int(10) NOT NULL,
  `member_rank` enum('3','2','1') NOT NULL DEFAULT '1',
  `is_pending` tinyint(11) NOT NULL DEFAULT 0,
  `created_at` datetime NOT NULL DEFAULT current_timestamp(),
  PRIMARY KEY (`user_id`, `group_id`),
  KEY `group_id` (`group_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

ALTER TABLE `users` ADD COLUMN IF NOT EXISTS `favourite_group` int(11) NOT NULL DEFAULT 0 AFTER `tutorial_finished`;
-- Home room of a group, kept for the website (the server uses groups_details.room_id)
ALTER TABLE `rooms` ADD COLUMN IF NOT EXISTS `group_id` int(11) NOT NULL DEFAULT 0 AFTER `rating`;

-- ==== update.1.7: Wordfilter ====
-- Words replaced in room chat/shout/whisper and console messages (case-insensitive, also inside other words) by
-- the setting wordfilter.word.replacement (default "bobba"). Global switch: setting wordfilter.enabled; reload with ":reload wordfilter".
-- is_bannable/is_filterable are kept for upstream compatibility and are not used by the server.
CREATE TABLE IF NOT EXISTS `wordfilter` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `word` varchar(100) NOT NULL,
  `is_bannable` int(11) NOT NULL DEFAULT 0,
  `is_filterable` int(11) NOT NULL DEFAULT 1,
  PRIMARY KEY (`id`),
  UNIQUE KEY `word` (`word`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

INSERT IGNORE INTO `wordfilter` (`word`) VALUES ('fuck'), ('shit'), ('bitch'), ('cunt'), ('asshole'), ('bastard');

-- Per receiver: 0 = this user sees chat and console messages unfiltered (v14 has no in-game toggle, set it from the website)
ALTER TABLE `users` ADD COLUMN IF NOT EXISTS `wordfilter_enabled` tinyint(1) NOT NULL DEFAULT 1 AFTER `sound_enabled`;

-- ==== update.1.7: Room ads ====
-- Billboard ads in public rooms (v14 GETROOMAD/ROOM_AD "CP"): one random enabled row per room_id is sent as
-- "<image url><TAB><click url>"; rooms without a row get "no ad" as before. Reload with ":reload ads" or RCON "refreshads".
-- is_loading_ad = 1 rows (room loading interstitials) are kept for upstream compatibility; v14 does not show them.
CREATE TABLE IF NOT EXISTS `rooms_ads` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `is_loading_ad` tinyint(1) NOT NULL DEFAULT 0,
  `room_id` int(11) NOT NULL,
  `url` varchar(255) DEFAULT NULL,
  `image` mediumtext NOT NULL,
  `enabled` tinyint(1) NOT NULL DEFAULT 1,
  PRIMARY KEY (`id`),
  KEY `room_id` (`room_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- ==== update.1.7: Player statistics + game history ====
-- Counters per user, written with an upsert (a row is created on the first update): online_time (seconds,
-- added on logout), battleball_games_won / snowstorm_games_won (players of the team with the most points, or the
-- best player in a one-team SnowStorm game, only with <game>.increase.points). BattleBall/SnowStorm points stay in
-- users.battleball_points / users.snowstorm_points, the login streak stays in users_achievements (ACH_Login).
CREATE TABLE IF NOT EXISTS `users_statistics` (
  `user_id` int(11) NOT NULL,
  `online_time` int(11) NOT NULL DEFAULT 0,
  `battleball_games_won` int(11) NOT NULL DEFAULT 0,
  `snowstorm_games_won` int(11) NOT NULL DEFAULT 0,
  PRIMARY KEY (`user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- Finished BattleBall/SnowStorm games, the last 15 per game type are listed in the game lobby again after a restart.
-- team_data is JSON: {"teamCount":2,"players":[{"score":10,"teamId":0,"userId":1}, ...]}
CREATE TABLE IF NOT EXISTS `games_played_history` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `game_name` text NOT NULL DEFAULT '',
  `game_creator` int(11) NOT NULL,
  `game_type` varchar(50) NOT NULL DEFAULT '',
  `map_id` int(11) NOT NULL,
  `winning_team` int(11) NOT NULL,
  `winning_team_score` int(11) NOT NULL,
  `extra_data` text NOT NULL,
  `team_data` text NOT NULL,
  `played_at` datetime NOT NULL DEFAULT current_timestamp(),
  PRIMARY KEY (`id`),
  KEY `game_type` (`game_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
