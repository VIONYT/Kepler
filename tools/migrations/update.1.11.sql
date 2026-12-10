-- ==== update.1.11: Remove duplicate rows from recycler_rewards, games_player_spawns and rank_fuserights ====
-- The old kepler.sql inserted every row of these tables twice (no key stopped it): the hotel's recycler showed each
-- reward twice, BattleBall loaded every spawn tile twice and rank_fuserights (unused, rights are in code) listed every
-- right twice. Only exact duplicates (every column equal, strings compared byte by byte) are deleted, one copy stays;
-- then a key stops new duplicates. Running this file again changes nothing.
--
-- If this migration fails with "Duplicate entry", the hotel has rows that share a key but differ in another column
-- (e.g. two different rewards with the same id). Nothing is changed: the check of each table runs before anything is
-- deleted. Find them with (the first query also lists exact copies, which this file removes itself):
--   SELECT * FROM recycler_rewards WHERE id IN (SELECT id FROM recycler_rewards GROUP BY id HAVING COUNT(*) > 1) ORDER BY id;
--   SELECT type, map_id, team_id, x, y, GROUP_CONCAT(rotation) FROM games_player_spawns GROUP BY type, map_id, team_id, x, y HAVING COUNT(DISTINCT rotation) > 1;
--   SELECT fuseright, GROUP_CONCAT(min_rank), GROUP_CONCAT(BINARY fuseright) FROM rank_fuserights GROUP BY fuseright HAVING COUNT(DISTINCT min_rank, BINARY fuseright) > 1;
-- then change or delete the wrong rows (keep one per key) and run this file again.

-- Check first: a temporary table with the target key over the distinct rows fails on conflicts before any change.
DROP TEMPORARY TABLE IF EXISTS `check_recycler_rewards`;
CREATE TEMPORARY TABLE `check_recycler_rewards` (PRIMARY KEY (`id`)) SELECT DISTINCT `id`, BINARY `sale_code` AS `sale_code_bin`,
  `item_cost`, `recycling_session_time_seconds`, `collection_time_seconds` FROM `recycler_rewards`;
DROP TEMPORARY TABLE IF EXISTS `check_games_player_spawns`;
CREATE TEMPORARY TABLE `check_games_player_spawns` (UNIQUE KEY `type_map_id_team_id_x_y` (`type`, `map_id`, `team_id`, `x`, `y`))
  SELECT DISTINCT `type`, `map_id`, `team_id`, `x`, `y`, `rotation` FROM `games_player_spawns`;
DROP TEMPORARY TABLE IF EXISTS `check_rank_fuserights`;
CREATE TEMPORARY TABLE `check_rank_fuserights` (PRIMARY KEY (`fuseright`)) SELECT DISTINCT `min_rank`, `fuseright`,
  BINARY `fuseright` AS `fuseright_bin` FROM `rank_fuserights`;

-- Number the rows (in table order) to delete every later copy of an earlier row; the first copy stays.
ALTER TABLE `recycler_rewards` ADD COLUMN IF NOT EXISTS `dedupe_row` int(11) NOT NULL AUTO_INCREMENT UNIQUE;
DELETE `b` FROM `recycler_rewards` `a` JOIN `recycler_rewards` `b` ON `a`.`dedupe_row` < `b`.`dedupe_row`
  AND `a`.`id` <=> `b`.`id` AND BINARY `a`.`sale_code` <=> BINARY `b`.`sale_code` AND `a`.`item_cost` <=> `b`.`item_cost`
  AND `a`.`recycling_session_time_seconds` <=> `b`.`recycling_session_time_seconds`
  AND `a`.`collection_time_seconds` <=> `b`.`collection_time_seconds`;
ALTER TABLE `recycler_rewards` DROP COLUMN IF EXISTS `dedupe_row`;
ALTER TABLE `recycler_rewards` ADD PRIMARY KEY IF NOT EXISTS (`id`);

ALTER TABLE `games_player_spawns` ADD COLUMN IF NOT EXISTS `dedupe_row` int(11) NOT NULL AUTO_INCREMENT UNIQUE;
DELETE `b` FROM `games_player_spawns` `a` JOIN `games_player_spawns` `b` ON `a`.`dedupe_row` < `b`.`dedupe_row`
  AND `a`.`type` <=> `b`.`type` AND `a`.`map_id` <=> `b`.`map_id` AND `a`.`team_id` <=> `b`.`team_id`
  AND `a`.`x` <=> `b`.`x` AND `a`.`y` <=> `b`.`y` AND `a`.`rotation` <=> `b`.`rotation`;
ALTER TABLE `games_player_spawns` DROP COLUMN IF EXISTS `dedupe_row`;
ALTER TABLE `games_player_spawns` ADD UNIQUE KEY IF NOT EXISTS `type_map_id_team_id_x_y` (`type`, `map_id`, `team_id`, `x`, `y`);

ALTER TABLE `rank_fuserights` ADD COLUMN IF NOT EXISTS `dedupe_row` int(11) NOT NULL AUTO_INCREMENT UNIQUE;
DELETE `b` FROM `rank_fuserights` `a` JOIN `rank_fuserights` `b` ON `a`.`dedupe_row` < `b`.`dedupe_row`
  AND `a`.`min_rank` <=> `b`.`min_rank` AND BINARY `a`.`fuseright` <=> BINARY `b`.`fuseright`;
ALTER TABLE `rank_fuserights` DROP COLUMN IF EXISTS `dedupe_row`;
ALTER TABLE `rank_fuserights` ADD PRIMARY KEY IF NOT EXISTS (`fuseright`);
