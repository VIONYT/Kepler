-- ==== update.1.7: Badge manager ====
-- Badge manager: badges given on room entry (reload with RCON "refreshroombadges")
CREATE TABLE IF NOT EXISTS `rooms_entry_badges` (
  `room_id` int(11) NOT NULL,
  `badge` varchar(15) NOT NULL,
  PRIMARY KEY (`room_id`, `badge`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
