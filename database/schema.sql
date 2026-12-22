CREATE TABLE rooms (
  room_id INT AUTO_INCREMENT PRIMARY KEY,
  room_code VARCHAR(50) UNIQUE NOT NULL,
  room_name VARCHAR(100) NOT NULL,
  price_per_night DECIMAL(10,2) NOT NULL CHECK (price_per_night > 0),
  base_price DECIMAL(10,2) NULL,
  current_price DECIMAL(10,2) NOT NULL DEFAULT 0.00,
  promo_valid_until DATETIME NULL,
  status ENUM('available', 'occupied', 'maintenance') DEFAULT 'available',
  category VARCHAR(50) NOT NULL,
  max_occupancy INT NOT NULL CHECK (max_occupancy >= 1)
);

-- Idempotent migration for existing bb_test databases (MariaDB 10.0.2+).
ALTER TABLE rooms ADD COLUMN IF NOT EXISTS base_price DECIMAL(10,2) NULL;
ALTER TABLE rooms ADD COLUMN IF NOT EXISTS current_price DECIMAL(10,2) NOT NULL DEFAULT 0.00;
ALTER TABLE rooms ADD COLUMN IF NOT EXISTS promo_valid_until DATETIME NULL;
UPDATE rooms SET current_price = price_per_night WHERE current_price = 0.00;

CREATE TABLE bookings (
  booking_id INT AUTO_INCREMENT PRIMARY KEY,
  booking_code VARCHAR(10) NOT NULL CHECK (booking_code REGEXP 'BK-[0-9A-Z]{6}'),
  room_id INT NULL,
  room_value VARCHAR(50) NULL,
  guests INT NOT NULL CHECK (guests >= 1),
  check_in_date DATE NOT NULL,
  check_out_date DATE NOT NULL CHECK (check_out_date > check_in_date),
  nights INT NOT NULL CHECK (nights > 0),
  price_per_night DECIMAL(10,2) NOT NULL DEFAULT 0.00 CHECK (price_per_night >= 0),
  total_price DECIMAL(10,2) NOT NULL CHECK (total_price >= 0),
  tourist_tax DECIMAL(10,2) NOT NULL DEFAULT 0.00 CHECK (tourist_tax >= 0),
  guest_nome VARCHAR(100) NOT NULL,
  guest_cognome VARCHAR(100) NULL DEFAULT NULL,
  guest_telefono VARCHAR(25) NULL DEFAULT NULL,
  guest_email VARCHAR(255) NULL DEFAULT NULL CHECK (guest_email IS NULL OR guest_email = '' OR guest_email REGEXP '^[^@]+@[^@]+\.[^@]+$'),
  orario_arrivo VARCHAR(50) NULL DEFAULT NULL,
  note TEXT NULL DEFAULT NULL,
  status ENUM('PENDING', 'PAYMENT_PENDING', 'CONFIRMED', 'CANCELLED') NOT NULL DEFAULT 'PENDING',
  source VARCHAR(50) NOT NULL DEFAULT 'DIRECT',
  checkin_status VARCHAR(50) NOT NULL DEFAULT 'NOT_CHECKED_IN',
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (room_id) REFERENCES rooms(room_id)
);

CREATE TABLE IF NOT EXISTS ota_blocks (
  id INT AUTO_INCREMENT PRIMARY KEY,
  room_id INT NOT NULL,
  source VARCHAR(30) NOT NULL,
  external_ref VARCHAR(150),
  check_in DATE NOT NULL,
  check_out DATE NOT NULL,
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_ota_blocks_room FOREIGN KEY (room_id) REFERENCES rooms(room_id),
  CONSTRAINT chk_ota_blocks_dates CHECK (check_out > check_in)
);

CREATE TABLE IF NOT EXISTS booking_guests (
  guest_id INT AUTO_INCREMENT PRIMARY KEY,
  booking_id INT NOT NULL,
  tipo_alloggiato VARCHAR(2) NOT NULL DEFAULT '16',
  cognome VARCHAR(50) NOT NULL,
  nome VARCHAR(30) NOT NULL,
  sesso CHAR(1) NOT NULL,
  data_nascita DATE,
  comune_nascita VARCHAR(9) NOT NULL DEFAULT '',
  provincia_nascita CHAR(2) NOT NULL DEFAULT '',
  stato_nascita VARCHAR(9) NOT NULL DEFAULT '',
  cittadinanza VARCHAR(9) NOT NULL DEFAULT '',
  tipo_documento VARCHAR(5) NOT NULL DEFAULT '',
  numero_documento VARCHAR(20) NOT NULL DEFAULT '',
  luogo_rilascio_documento VARCHAR(9) NOT NULL DEFAULT '',
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  CONSTRAINT fk_booking_guests_booking FOREIGN KEY (booking_id)
    REFERENCES bookings(booking_id) ON DELETE CASCADE
);

-- Safe to run against existing bb_demo databases; existing bookings become PENDING.
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS status ENUM('PENDING', 'CONFIRMED', 'CANCELLED') NOT NULL DEFAULT 'PENDING';
ALTER TABLE bookings MODIFY COLUMN status ENUM('PENDING', 'PAYMENT_PENDING', 'CONFIRMED', 'CANCELLED') NOT NULL DEFAULT 'PENDING';
-- Keep the foreign key to rooms: MariaDB permits NULL while still enforcing it for assigned room IDs.
-- Run these ALTERs on existing databases to enable the Planning's "Non assegnata" row.
ALTER TABLE bookings MODIFY COLUMN room_id INT NULL;
ALTER TABLE bookings MODIFY COLUMN room_value VARCHAR(50) NULL;
ALTER TABLE bookings MODIFY COLUMN price_per_night DECIMAL(10,2) NOT NULL DEFAULT 0.00 CHECK (price_per_night >= 0);
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS tourist_tax DECIMAL(10,2) NOT NULL DEFAULT 0.00 CHECK (tourist_tax >= 0);
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS source VARCHAR(50) NOT NULL DEFAULT 'DIRECT';
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS checkin_status VARCHAR(50) NOT NULL DEFAULT 'NOT_CHECKED_IN';
ALTER TABLE bookings MODIFY COLUMN guest_cognome VARCHAR(100) NULL DEFAULT NULL;
ALTER TABLE bookings MODIFY COLUMN guest_telefono VARCHAR(25) NULL DEFAULT NULL;
ALTER TABLE bookings MODIFY COLUMN guest_email VARCHAR(255) NULL DEFAULT NULL CHECK (guest_email IS NULL OR guest_email = '' OR guest_email REGEXP '^[^@]+@[^@]+\.[^@]+$');
ALTER TABLE bookings MODIFY COLUMN orario_arrivo VARCHAR(50) NULL DEFAULT NULL;
ALTER TABLE bookings MODIFY COLUMN note TEXT NULL DEFAULT NULL;

-- Daily rates for room-specific pricing overrides
CREATE TABLE IF NOT EXISTS daily_rates (
  rate_id INT AUTO_INCREMENT PRIMARY KEY,
  room_id INT NOT NULL,
  rate_date DATE NOT NULL,
  price DECIMAL(10,2) NOT NULL DEFAULT 0.00 CHECK (price >= 0),
  CONSTRAINT fk_daily_rates_room FOREIGN KEY (room_id) REFERENCES rooms(room_id),
  CONSTRAINT uq_daily_rates_room_date UNIQUE (room_id, rate_date)
);

-- Initial rooms data aligned with frontend (deluxe, romantica, panoramica, superior, familiare)
INSERT INTO rooms (room_code, room_name, price_per_night, current_price, category, max_occupancy) VALUES
('deluxe', 'Camera Deluxe', 95.00, 95.00, 'coppia', 2),
('romantica', 'Suite Romantica', 130.00, 130.00, 'coppia', 2),
('panoramica', 'Camera Vista Panoramica', 110.00, 110.00, 'vista', 2),
('superior', 'Camera Superior', 85.00, 85.00, 'coppia', 2),
('familiare', 'Suite Familiare', 150.00, 150.00, 'famiglia', 4);
