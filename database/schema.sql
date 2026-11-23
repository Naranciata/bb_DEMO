CREATE TABLE rooms (
  room_id INT AUTO_INCREMENT PRIMARY KEY,
  room_code VARCHAR(50) UNIQUE NOT NULL,
  room_name VARCHAR(100) NOT NULL,
  price_per_night DECIMAL(10,2) NOT NULL CHECK (price_per_night > 0),
  status ENUM('available', 'occupied', 'maintenance') DEFAULT 'available',
  category VARCHAR(50) NOT NULL,
  max_occupancy INT NOT NULL CHECK (max_occupancy >= 1)
);

CREATE TABLE bookings (
  booking_id INT AUTO_INCREMENT PRIMARY KEY,
  booking_code VARCHAR(10) NOT NULL CHECK (booking_code REGEXP 'BK-[0-9A-Z]{6}'),
  room_id INT NOT NULL,
  room_value VARCHAR(50) NOT NULL,
  guests INT NOT NULL CHECK (guests >= 1),
  check_in_date DATE NOT NULL,
  check_out_date DATE NOT NULL CHECK (check_out_date > check_in_date),
  nights INT NOT NULL CHECK (nights > 0),
  price_per_night DECIMAL(10,2) NOT NULL CHECK (price_per_night > 0),
  total_price DECIMAL(10,2) NOT NULL CHECK (total_price >= 0),
  tourist_tax DECIMAL(10,2) NOT NULL DEFAULT 0.00 CHECK (tourist_tax >= 0),
  guest_nome VARCHAR(100) NOT NULL,
  guest_cognome VARCHAR(100) NOT NULL,
  guest_telefono VARCHAR(25) NOT NULL,
  guest_email VARCHAR(255) NOT NULL CHECK (guest_email REGEXP '^[^@]+@[^@]+\.[^@]+$'),
  orario_arrivo VARCHAR(50) NOT NULL,
  note TEXT,
  status ENUM('PENDING', 'PAYMENT_PENDING', 'CONFIRMED', 'CANCELLED') NOT NULL DEFAULT 'PENDING',
  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
  FOREIGN KEY (room_id) REFERENCES rooms(room_id)
);

-- Safe to run against existing bb_demo databases; existing bookings become PENDING.
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS status ENUM('PENDING', 'CONFIRMED', 'CANCELLED') NOT NULL DEFAULT 'PENDING';
ALTER TABLE bookings MODIFY COLUMN status ENUM('PENDING', 'PAYMENT_PENDING', 'CONFIRMED', 'CANCELLED') NOT NULL DEFAULT 'PENDING';
ALTER TABLE bookings ADD COLUMN IF NOT EXISTS tourist_tax DECIMAL(10,2) NOT NULL DEFAULT 0.00 CHECK (tourist_tax >= 0);

-- Initial rooms data aligned with frontend (deluxe, romantica, panoramica, superior, familiare)
INSERT INTO rooms (room_code, room_name, price_per_night, category, max_occupancy) VALUES
('deluxe', 'Camera Deluxe', 95.00, 'coppia', 2),
('romantica', 'Suite Romantica', 130.00, 'coppia', 2),
('panoramica', 'Camera Vista Panoramica', 110.00, 'vista', 2),
('superior', 'Camera Superior', 85.00, 'coppia', 2),
('familiare', 'Suite Familiare', 150.00, 'famiglia', 4);
