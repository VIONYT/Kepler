-- ==== update.1.8: News ====
-- News articles for Kepler-Web (/articles, news box on /me). Written by staff in the housekeeping area. Only rows with
-- is_published = 1 are shown to normal users (rank >= 2 also sees drafts). is_future_published = 1 publishes the row
-- once created_at has passed (Kepler-Web watchdog). full_story is BBCode (HTML is escaped), topstory is an image file
-- in <static.content.path>/c_images/Top_Story_Images/ unless topstory_override holds a full image URL.
CREATE TABLE IF NOT EXISTS `site_articles` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `title` varchar(64) DEFAULT 'Undefined Title',
  `author_id` int(11) DEFAULT NULL,
  `author_override` varchar(50) NOT NULL DEFAULT '',
  `short_story` mediumtext DEFAULT NULL,
  `full_story` mediumtext DEFAULT 'Undefined Description',
  `topstory` varchar(500) DEFAULT '300x187_TS_xantial',
  `topstory_override` longtext NOT NULL DEFAULT '',
  `article_image` mediumtext NOT NULL DEFAULT '',
  `is_published` tinyint(1) NOT NULL DEFAULT 0,
  `is_future_published` tinyint(1) NOT NULL DEFAULT 0,
  `views` int(11) DEFAULT 0,
  `created_at` datetime NOT NULL DEFAULT current_timestamp(),
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- News categories (/articles/category/<category_index>)
CREATE TABLE IF NOT EXISTS `article_categories` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `label` varchar(50) NOT NULL,
  `category_index` varchar(50) NOT NULL,
  PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

INSERT IGNORE INTO `article_categories` (`id`, `label`, `category_index`) VALUES
	(1, 'Fansites', 'fansites'),
	(2, 'Events', 'events'),
	(3, 'Competitions & Polls', 'competitions'),
	(4, 'Staff Picks', 'staff_picks'),
	(5, 'Celebrity Visits', 'celebrity_visits'),
	(6, 'Safety & Security', 'safety'),
	(7, 'Technical Updates', 'technical_updates'),
	(8, 'Furniture News', 'furniture_news'),
	(9, 'Special Offers', 'credit_promo'),
	(10, 'Sponsored', 'sponsored'),
	(11, 'Other', 'other');

-- Article <-> category
CREATE TABLE IF NOT EXISTS `site_articles_categories` (
  `article_id` int(11) NOT NULL,
  `category_id` int(11) NOT NULL,
  PRIMARY KEY (`article_id`, `category_id`),
  KEY `category_id` (`category_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;

-- ==== update.1.8: Minimail ====
-- Minimail for Kepler-Web (box "My Messages" on /me). Every message is stored twice: one copy per owner
-- (target_id = sender for the "Sent" folder, target_id = to_id for the recipient's inbox), so both can trash and
-- delete their copy independently. is_deleted = 1 hides the copy for good (kept for staff). subject and message are
-- plain text / BBCode, escaped on output. conversation_id = id of the first message of a reply chain (0 = none).
CREATE TABLE IF NOT EXISTS `cms_minimail` (
  `id` int(11) NOT NULL AUTO_INCREMENT,
  `target_id` int(11) NOT NULL,
  `sender_id` int(11) NOT NULL,
  `to_id` int(11) NOT NULL,
  `is_read` tinyint(1) NOT NULL DEFAULT 0,
  `subject` varchar(100) NOT NULL DEFAULT '',
  `message` text NOT NULL,
  `date_sent` datetime NOT NULL DEFAULT current_timestamp(),
  `conversation_id` int(11) NOT NULL DEFAULT 0,
  `is_trash` tinyint(1) NOT NULL DEFAULT 0,
  `is_deleted` tinyint(1) NOT NULL DEFAULT 0,
  PRIMARY KEY (`id`),
  KEY `target_id` (`target_id`, `is_deleted`, `is_trash`),
  KEY `conversation_id` (`conversation_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci;
