-- ===================================================================
-- Pragati University Canteen Order App
-- MySQL 8.0 Database Initialization Script
-- ===================================================================

-- 1. Create Database if not exists
CREATE DATABASE IF NOT EXISTS `pragati_canteen`
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE `pragati_canteen`;

-- 2. Users Table
CREATE TABLE IF NOT EXISTS `users` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
  `full_name` VARCHAR(100) NOT NULL,
  `registration_id` VARCHAR(50) NOT NULL UNIQUE,
  `email` VARCHAR(120) NOT NULL UNIQUE,
  `password` VARCHAR(255) NOT NULL,
  `phone` VARCHAR(20),
  `department` VARCHAR(100),
  `role` VARCHAR(20) NOT NULL,
  `active` BOOLEAN NOT NULL DEFAULT TRUE,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX `idx_user_reg_id` (`registration_id`),
  INDEX `idx_user_email` (`email`),
  INDEX `idx_user_role` (`role`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 3. Food Categories Table
CREATE TABLE IF NOT EXISTS `food_categories` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
  `category_name` VARCHAR(100) NOT NULL UNIQUE,
  `description` VARCHAR(255),
  `active` BOOLEAN NOT NULL DEFAULT TRUE,
  `display_order` INT NOT NULL DEFAULT 0,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX `idx_category_name` (`category_name`),
  INDEX `idx_category_active` (`active`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 4. Food Items Table
CREATE TABLE IF NOT EXISTS `food_items` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
  `food_name` VARCHAR(150) NOT NULL,
  `description` VARCHAR(1000),
  `category_id` BIGINT NOT NULL,
  `price` DECIMAL(10, 2) NOT NULL,
  `image_url` VARCHAR(500),
  `available_stock` INT NOT NULL DEFAULT 0,
  `active` BOOLEAN NOT NULL DEFAULT TRUE,
  `available_today` BOOLEAN NOT NULL DEFAULT TRUE,
  `meal_type` VARCHAR(30) NOT NULL,
  `is_veg` BOOLEAN NOT NULL DEFAULT TRUE,
  `prep_time` VARCHAR(50),
  `is_popular` BOOLEAN NOT NULL DEFAULT FALSE,
  `version` BIGINT DEFAULT 0,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX `idx_food_name` (`food_name`),
  INDEX `idx_food_category` (`category_id`),
  INDEX `idx_food_active` (`active`),
  INDEX `idx_food_available_today` (`available_today`),
  CONSTRAINT `fk_food_category` FOREIGN KEY (`category_id`) REFERENCES `food_categories` (`id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 5. Daily Menu Items Table
CREATE TABLE IF NOT EXISTS `daily_menu_items` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
  `menu_date` DATE NOT NULL,
  `food_item_id` BIGINT NOT NULL,
  `available` BOOLEAN NOT NULL DEFAULT TRUE,
  `special_note` VARCHAR(255),
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  UNIQUE KEY `uk_date_food_item` (`menu_date`, `food_item_id`),
  INDEX `idx_menu_date` (`menu_date`),
  INDEX `idx_menu_available` (`available`),
  CONSTRAINT `fk_daily_menu_food` FOREIGN KEY (`food_item_id`) REFERENCES `food_items` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6. Carts Table
CREATE TABLE IF NOT EXISTS `carts` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
  `user_id` BIGINT NOT NULL UNIQUE,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX `idx_cart_user` (`user_id`),
  CONSTRAINT `fk_cart_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 7. Cart Items Table
CREATE TABLE IF NOT EXISTS `cart_items` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
  `cart_id` BIGINT NOT NULL,
  `food_item_id` BIGINT NOT NULL,
  `quantity` INT NOT NULL DEFAULT 1,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  UNIQUE KEY `uk_cart_food_item` (`cart_id`, `food_item_id`),
  INDEX `idx_cart_item_cart` (`cart_id`),
  INDEX `idx_cart_item_food` (`food_item_id`),
  CONSTRAINT `fk_cart_item_cart` FOREIGN KEY (`cart_id`) REFERENCES `carts` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_cart_item_food` FOREIGN KEY (`food_item_id`) REFERENCES `food_items` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 8. Orders Table (Module 4)
CREATE TABLE IF NOT EXISTS `orders` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
  `order_number` VARCHAR(32) NOT NULL UNIQUE,
  `token_number` VARCHAR(16) NOT NULL,
  `user_id` BIGINT NOT NULL,
  `order_date` DATETIME NOT NULL,
  `subtotal` DECIMAL(10, 2) NOT NULL,
  `tax` DECIMAL(10, 2) NOT NULL,
  `total_amount` DECIMAL(10, 2) NOT NULL,
  `order_status` VARCHAR(32) NOT NULL,
  `payment_status` VARCHAR(32) NOT NULL,
  `payment_method` VARCHAR(64),
  `razorpay_payment_id` VARCHAR(64),
  `razorpay_order_id` VARCHAR(64),
  `idempotency_key` VARCHAR(64) UNIQUE,
  `stock_reserved` BOOLEAN NOT NULL DEFAULT TRUE,
  `payment_expires_at` DATETIME,
  `special_instructions` VARCHAR(500),
  `admin_note` VARCHAR(500),
  `cancellation_reason` VARCHAR(500),
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX `idx_order_number` (`order_number`),
  INDEX `idx_order_user` (`user_id`),
  INDEX `idx_order_status` (`order_status`),
  INDEX `idx_order_rzp_order` (`razorpay_order_id`),
  INDEX `idx_order_date` (`order_date`),
  CONSTRAINT `fk_order_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 9. Order Items Table (Module 4)
CREATE TABLE IF NOT EXISTS `order_items` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
  `order_id` BIGINT NOT NULL,
  `food_item_id` BIGINT NOT NULL,
  `food_name_snapshot` VARCHAR(150) NOT NULL,
  `category_name_snapshot` VARCHAR(100) NOT NULL,
  `unit_price_snapshot` DECIMAL(10, 2) NOT NULL,
  `quantity` INT NOT NULL,
  `item_subtotal` DECIMAL(10, 2) NOT NULL,
  INDEX `idx_order_item_order` (`order_id`),
  INDEX `idx_order_item_food` (`food_item_id`),
  CONSTRAINT `fk_order_item_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_order_item_food` FOREIGN KEY (`food_item_id`) REFERENCES `food_items` (`id`) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 10. Payments Table (Module 5)
CREATE TABLE IF NOT EXISTS `payments` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
  `order_id` BIGINT NOT NULL,
  `razorpay_order_id` VARCHAR(64) NOT NULL,
  `razorpay_payment_id` VARCHAR(64),
  `amount` DECIMAL(10, 2) NOT NULL,
  `currency` VARCHAR(10) NOT NULL DEFAULT 'INR',
  `payment_status` VARCHAR(32) NOT NULL,
  `payment_method` VARCHAR(64),
  `signature_verified` BOOLEAN NOT NULL DEFAULT FALSE,
  `failure_reason` VARCHAR(500),
  `captured_at` DATETIME,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  INDEX `idx_payment_order` (`order_id`),
  INDEX `idx_payment_rzp_order_id` (`razorpay_order_id`),
  INDEX `idx_payment_rzp_payment_id` (`razorpay_payment_id`),
  INDEX `idx_payment_status` (`payment_status`),
  CONSTRAINT `fk_payment_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 11. Payment Webhook Events Table (Module 5)
CREATE TABLE IF NOT EXISTS `payment_webhook_events` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
  `event_id` VARCHAR(100) NOT NULL UNIQUE,
  `event_type` VARCHAR(64) NOT NULL,
  `razorpay_order_id` VARCHAR(64),
  `razorpay_payment_id` VARCHAR(64),
  `processed` BOOLEAN NOT NULL DEFAULT FALSE,
  `status` VARCHAR(32),
  `failure_reason` VARCHAR(500),
  `payload` LONGTEXT,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `processed_at` DATETIME,
  INDEX `idx_webhook_event_id` (`event_id`),
  INDEX `idx_webhook_event_type` (`event_type`),
  INDEX `idx_webhook_rzp_order_id` (`razorpay_order_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 12. Order Status History Table (Module 6)
CREATE TABLE IF NOT EXISTS `order_status_history` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
  `order_id` BIGINT NOT NULL,
  `previous_status` VARCHAR(32),
  `new_status` VARCHAR(32) NOT NULL,
  `changed_by` VARCHAR(100) NOT NULL,
  `changed_by_role` VARCHAR(30),
  `changed_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `remarks` VARCHAR(500),
  INDEX `idx_osh_order` (`order_id`),
  INDEX `idx_osh_changed_at` (`changed_at`),
  INDEX `idx_osh_new_status` (`new_status`),
  CONSTRAINT `fk_osh_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 13. Notifications Table (Module 6)
CREATE TABLE IF NOT EXISTS `notifications` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
  `user_id` BIGINT NOT NULL,
  `order_id` BIGINT,
  `title` VARCHAR(150) NOT NULL,
  `message` VARCHAR(1000) NOT NULL,
  `notification_type` VARCHAR(40) NOT NULL,
  `is_read` BOOLEAN NOT NULL DEFAULT FALSE,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `read_at` DATETIME,
  UNIQUE KEY `uk_notif_user_order_type` (`user_id`, `order_id`, `notification_type`),
  INDEX `idx_notif_user` (`user_id`),
  INDEX `idx_notif_order` (`order_id`),
  INDEX `idx_notif_user_read` (`user_id`, `is_read`),
  INDEX `idx_notif_created_at` (`created_at`),
  CONSTRAINT `fk_notif_user` FOREIGN KEY (`user_id`) REFERENCES `users` (`id`) ON DELETE CASCADE,
  CONSTRAINT `fk_notif_order` FOREIGN KEY (`order_id`) REFERENCES `orders` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 14. Stock Audit Logs Table (Module 7)
CREATE TABLE IF NOT EXISTS `stock_audit_logs` (
  `id` BIGINT AUTO_INCREMENT PRIMARY KEY,
  `food_item_id` BIGINT NOT NULL,
  `food_name_snapshot` VARCHAR(150) NOT NULL,
  `previous_stock` INT NOT NULL,
  `new_stock` INT NOT NULL,
  `delta` INT NOT NULL,
  `adjusted_by` VARCHAR(100) NOT NULL,
  `reason` VARCHAR(255),
  `adjusted_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  INDEX `idx_stock_audit_food` (`food_item_id`),
  INDEX `idx_stock_audit_at` (`adjusted_at`),
  CONSTRAINT `fk_stock_audit_food` FOREIGN KEY (`food_item_id`) REFERENCES `food_items` (`id`) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Verify database creation
SELECT 'Database pragati_canteen schema initialized successfully' AS Status;

