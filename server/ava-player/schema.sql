-- AVA Player account & subscription tables (MariaDB 10.6, database ava_player)
-- Safe to re-run: every statement uses IF NOT EXISTS.

CREATE TABLE IF NOT EXISTS users (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  phone VARCHAR(20) NOT NULL,
  name VARCHAR(80) NOT NULL DEFAULT '',
  created_at DATETIME NOT NULL,
  last_login_at DATETIME NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uniq_phone (phone)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sessions (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id INT UNSIGNED NOT NULL,
  token_hash CHAR(64) NOT NULL,
  expires_at DATETIME NOT NULL,
  created_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uniq_token (token_hash),
  KEY idx_user (user_id),
  KEY idx_expires (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS otp_codes (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  phone VARCHAR(20) NOT NULL,
  code_hash CHAR(64) NOT NULL,
  expires_at DATETIME NOT NULL,
  attempts TINYINT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  ip VARCHAR(64) NOT NULL DEFAULT '',
  PRIMARY KEY (id),
  KEY idx_phone (phone),
  KEY idx_ip_time (ip, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS subscriptions (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id INT UNSIGNED NOT NULL,
  plan VARCHAR(20) NOT NULL,
  days INT UNSIGNED NOT NULL,
  starts_at DATETIME NOT NULL,
  expires_at DATETIME NOT NULL,
  source VARCHAR(20) NOT NULL DEFAULT 'redeem',
  ref VARCHAR(120) NOT NULL DEFAULT '',
  created_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  KEY idx_user_expiry (user_id, expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS purchases (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id INT UNSIGNED NOT NULL,
  store VARCHAR(20) NOT NULL,
  product_id VARCHAR(120) NOT NULL,
  ref CHAR(64) NOT NULL,
  plan VARCHAR(20) NOT NULL,
  amount INT UNSIGNED NOT NULL DEFAULT 0,
  status VARCHAR(20) NOT NULL DEFAULT 'verified',
  created_at DATETIME NOT NULL,
  verified_at DATETIME NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uniq_ref (ref),
  KEY idx_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS redeem_codes (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  code VARCHAR(40) NOT NULL,
  plan VARCHAR(20) NOT NULL DEFAULT 'custom',
  days INT UNSIGNED NOT NULL DEFAULT 0,
  max_uses INT UNSIGNED NOT NULL DEFAULT 1,
  used_count INT UNSIGNED NOT NULL DEFAULT 0,
  active TINYINT(1) NOT NULL DEFAULT 1,
  expires_at DATETIME NULL,
  created_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uniq_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS devices (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  device_id VARCHAR(64) NOT NULL,
  brand VARCHAR(64) NOT NULL DEFAULT '',
  model VARCHAR(96) NOT NULL DEFAULT '',
  manufacturer VARCHAR(64) NOT NULL DEFAULT '',
  sdk TINYINT UNSIGNED NOT NULL DEFAULT 0,
  android_release VARCHAR(24) NOT NULL DEFAULT '',
  app_version_code INT UNSIGNED NOT NULL DEFAULT 0,
  app_version_name VARCHAR(32) NOT NULL DEFAULT '',
  user_id INT UNSIGNED NULL,
  launches INT UNSIGNED NOT NULL DEFAULT 0,
  ip VARCHAR(64) NOT NULL DEFAULT '',
  first_seen_at DATETIME NOT NULL,
  last_seen_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uniq_device (device_id),
  KEY idx_user (user_id),
  KEY idx_last_seen (last_seen_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS stats_daily (
  day DATE NOT NULL,
  metric VARCHAR(32) NOT NULL,
  count INT UNSIGNED NOT NULL DEFAULT 0,
  PRIMARY KEY (day, metric)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sms_log (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  phone VARCHAR(20) NOT NULL DEFAULT '',
  purpose VARCHAR(24) NOT NULL DEFAULT '',
  pattern_code VARCHAR(80) NOT NULL DEFAULT '',
  status VARCHAR(12) NOT NULL DEFAULT '',
  http_code SMALLINT NOT NULL DEFAULT 0,
  detail VARCHAR(255) NOT NULL DEFAULT '',
  created_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  KEY idx_time (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS admin_login_log (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  username VARCHAR(64) NOT NULL DEFAULT '',
  ip VARCHAR(64) NOT NULL DEFAULT '',
  user_agent VARCHAR(255) NOT NULL DEFAULT '',
  success TINYINT(1) NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  KEY idx_time (created_at),
  KEY idx_ip_time (ip, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS api_rate (
  rkey VARCHAR(80) NOT NULL,
  hits INT UNSIGNED NOT NULL DEFAULT 0,
  expires_at DATETIME NOT NULL,
  PRIMARY KEY (rkey),
  KEY idx_expires (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------- Custom plans (managed from the panel) ----------
CREATE TABLE IF NOT EXISTS plans (
  id VARCHAR(24) NOT NULL,
  title VARCHAR(80) NOT NULL,
  days INT UNSIGNED NOT NULL DEFAULT 30,
  price INT UNSIGNED NOT NULL DEFAULT 0,
  description VARCHAR(255) NOT NULL DEFAULT '',
  badge VARCHAR(40) NOT NULL DEFAULT '',
  features TEXT NULL,
  product_myket VARCHAR(120) NOT NULL DEFAULT '',
  product_bazaar VARCHAR(120) NOT NULL DEFAULT '',
  sort_order INT NOT NULL DEFAULT 0,
  active TINYINT(1) NOT NULL DEFAULT 1,
  gift_eligible TINYINT(1) NOT NULL DEFAULT 1,
  max_upload_mb INT UNSIGNED NOT NULL DEFAULT 0,
  monthly_upload_mb INT UNSIGNED NOT NULL DEFAULT 0,
  max_devices INT UNSIGNED NOT NULL DEFAULT 0,
  ai_quota INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NULL,
  PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------- Welcome gift (granted once per user) ----------
CREATE TABLE IF NOT EXISTS user_gifts (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id INT UNSIGNED NOT NULL,
  amount INT UNSIGNED NOT NULL DEFAULT 0,
  unit VARCHAR(8) NOT NULL DEFAULT 'hours',
  popup_seen TINYINT(1) NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  seen_at DATETIME NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uniq_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------- User media (uploaded by subscribers, quota-limited) ----------
CREATE TABLE IF NOT EXISTS media_items (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  owner_id INT UNSIGNED NOT NULL,
  token CHAR(32) NOT NULL,
  file_name VARCHAR(80) NOT NULL DEFAULT '',
  kind VARCHAR(8) NOT NULL DEFAULT 'audio',
  title VARCHAR(160) NOT NULL DEFAULT '',
  artist VARCHAR(120) NOT NULL DEFAULT '',
  mime VARCHAR(100) NOT NULL DEFAULT '',
  size_bytes BIGINT UNSIGNED NOT NULL DEFAULT 0,
  duration_ms INT UNSIGNED NOT NULL DEFAULT 0,
  public_url VARCHAR(255) NOT NULL DEFAULT '',
  created_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uniq_token (token),
  KEY idx_owner (owner_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS media_quota (
  user_id INT UNSIGNED NOT NULL,
  month CHAR(7) NOT NULL,
  used_bytes BIGINT UNSIGNED NOT NULL DEFAULT 0,
  PRIMARY KEY (user_id, month)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6-digit share codes that send an uploaded song/video to another user.
CREATE TABLE IF NOT EXISTS media_shares (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  media_id INT UNSIGNED NOT NULL,
  sender_id INT UNSIGNED NOT NULL,
  code CHAR(6) NOT NULL,
  expires_at DATETIME NOT NULL,
  used_by INT UNSIGNED NULL,
  used_at DATETIME NULL,
  created_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uniq_code (code),
  KEY idx_media (media_id),
  KEY idx_expires (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS inbox (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id INT UNSIGNED NOT NULL,
  media_id INT UNSIGNED NOT NULL,
  from_id INT UNSIGNED NOT NULL DEFAULT 0,
  from_name VARCHAR(80) NOT NULL DEFAULT '',
  created_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  KEY idx_user (user_id),
  KEY idx_media (media_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ---------- Synchronized listen/watch rooms ----------
CREATE TABLE IF NOT EXISTS sync_rooms (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  code CHAR(6) NOT NULL,
  host_id INT UNSIGNED NOT NULL,
  media_id INT UNSIGNED NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL,
  updated_at DATETIME NOT NULL,
  closed_at DATETIME NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uniq_code (code),
  KEY idx_host (host_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sync_members (
  room_id INT UNSIGNED NOT NULL,
  user_id INT UNSIGNED NOT NULL DEFAULT 0,
  guest_key VARCHAR(48) NOT NULL DEFAULT '',
  name VARCHAR(80) NOT NULL DEFAULT '',
  joined_at DATETIME NOT NULL,
  last_seen_at DATETIME NOT NULL,
  PRIMARY KEY (room_id, user_id, guest_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sync_state (
  room_id INT UNSIGNED NOT NULL,
  media_id INT UNSIGNED NOT NULL DEFAULT 0,
  title VARCHAR(160) NOT NULL DEFAULT '',
  kind VARCHAR(8) NOT NULL DEFAULT 'audio',
  position_ms BIGINT NOT NULL DEFAULT 0,
  duration_ms BIGINT NOT NULL DEFAULT 0,
  playing TINYINT(1) NOT NULL DEFAULT 0,
  version INT UNSIGNED NOT NULL DEFAULT 1,
  updated_at_ms BIGINT UNSIGNED NOT NULL DEFAULT 0,
  PRIMARY KEY (room_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Playlist of songs inside a room (multi-song rooms).
CREATE TABLE IF NOT EXISTS sync_queue (
  id INT UNSIGNED NOT NULL AUTO_INCREMENT,
  room_id INT UNSIGNED NOT NULL,
  media_id INT UNSIGNED NOT NULL,
  title VARCHAR(160) NOT NULL DEFAULT '',
  kind VARCHAR(8) NOT NULL DEFAULT 'audio',
  duration_ms BIGINT NOT NULL DEFAULT 0,
  added_at DATETIME NOT NULL,
  PRIMARY KEY (id),
  KEY idx_room (room_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
