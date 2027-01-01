-- Idempotent catalog & inventory seed data for shopping-cart-backend (24 products across 6 categories).
-- Works on both local Docker PostgreSQL (shopping-cart-pg) and GCP Cloud SQL PostgreSQL.
--
-- Run locally:
--   docker exec -i shopping-cart-pg psql -U postgres -d shopping_db < docker/seed-catalog.sql

INSERT INTO product_schema.products (sku, name, description, category, price, image_url, created_at)
VALUES
  -- Electronics
  ('ELC-HP-101', 'Apex ANC Wireless Headphones', 'Over-ear Bluetooth 5.4 headphones with adaptive noise cancellation and 40-hour battery life.', 'Electronics', 249.99, NULL, NOW()),
  ('ELC-KB-102', 'Tactile 75% Mechanical Keyboard', 'Hot-swappable aluminum wireless keyboard with PBT keycaps and subtle white backlighting.', 'Electronics', 139.00, NULL, NOW()),
  ('ELC-MN-103', 'UltraSharp 27" 4K USB-C Monitor', 'IPS display with 99% sRGB coverage, 65W power delivery, and ergonomic height-adjustable stand.', 'Electronics', 379.50, NULL, NOW()),
  ('ELC-SS-104', 'Pocket NVMe SSD 2TB', 'Rugged USB-C 3.2 Gen 2x2 external solid-state drive with up to 2,000 MB/s read speeds.', 'Electronics', 169.99, NULL, NOW()),

  -- Home & Kitchen
  ('HOM-CF-201', 'Barista Compact Espresso Machine', '15-bar stainless steel espresso maker with integrated steam wand and PID temperature control.', 'Home & Kitchen', 329.00, NULL, NOW()),
  ('HOM-AF-202', 'Digital Dual-Zone Air Fryer 6QT', 'Ceramic-coated basket with 8 presets, crisp finish technology, and dishwasher-safe tray.', 'Home & Kitchen', 119.99, NULL, NOW()),
  ('HOM-SK-203', 'Pre-Seasoned Cast Iron Skillet 12"', 'Heavy-gauge heirloom skillet for searing, baking, and stovetop-to-oven cooking.', 'Home & Kitchen', 44.95, NULL, NOW()),
  ('HOM-KN-204', 'Forged 8" Chef Knife', 'High-carbon German steel blade with balanced full-tang handle for everyday prep.', 'Home & Kitchen', 89.00, NULL, NOW()),

  -- Apparel
  ('APP-SW-301', 'Merino Wool Crewneck Sweater', 'Breathable midweight knit crafted from 100% extrafine merino wool in charcoal gray.', 'Apparel', 98.00, NULL, NOW()),
  ('APP-JK-302', 'Weather-Resistant Commuter Jacket', 'Lightweight stretch shell with taped seams, storm cuffs, and hidden zip pockets.', 'Apparel', 145.00, NULL, NOW()),
  ('APP-SH-303', 'Strider Road Running Shoes', 'Responsive dual-density foam midsole with engineered mesh upper for daily miles.', 'Apparel', 129.95, NULL, NOW()),
  ('APP-BP-304', 'Daytripper 24L Laptop Backpack', 'Water-repellent recycled nylon pack with padded 16" laptop sleeve and luggage pass-through.', 'Apparel', 112.00, NULL, NOW()),

  -- Fitness & Outdoors
  ('FIT-DB-401', 'Quick-Select Adjustable Dumbbells', 'Space-saving pair adjusting from 5 to 52.5 lbs each in 2.5-lb increments.', 'Fitness & Outdoors', 299.00, NULL, NOW()),
  ('FIT-YM-402', 'GripPro Cork Yoga Mat 6mm', 'Naturally antimicrobial cork surface with high-density TPE cushioning and carry strap.', 'Fitness & Outdoors', 64.00, NULL, NOW()),
  ('FIT-BT-403', 'Insulated Steel Bottle 32oz', 'Triple-wall vacuum stainless flask keeping drinks cold 24 hours or hot 12 hours.', 'Fitness & Outdoors', 34.99, NULL, NOW()),
  ('FIT-LT-404', 'Solar LED Camping Lantern', 'Rechargeable IPX5 lantern with warm dimming, USB-C phone backup, and folding hook.', 'Fitness & Outdoors', 39.50, NULL, NOW()),

  -- Books & Stationery
  ('BKS-SD-501', 'Designing Cloud-Native Systems', 'Practical architecture handbook covering distributed data, API gateways, and observability.', 'Books & Stationery', 49.99, NULL, NOW()),
  ('BKS-PN-502', 'Matte Brass Fountain Pen', 'Refillable fine-nib pen with balanced metal body and converter included.', 'Books & Stationery', 42.00, NULL, NOW()),
  ('BKS-NB-503', 'Hardcover Dot-Grid Notebook A5', '120gsm bleed-resistant ivory paper, lay-flat sewn binding, and 192 numbered pages.', 'Books & Stationery', 24.50, NULL, NOW()),
  ('BKS-DL-504', 'Architect LED Desk Lamp', 'Stepless brightness and color temperature control (2700K-6500K) with memory timer.', 'Books & Stationery', 59.00, NULL, NOW()),

  -- Smart Home
  ('SMH-TH-601', 'EcoSense Smart Thermostat', 'Matter-compatible learning thermostat with energy usage insights and app scheduling.', 'Smart Home', 189.00, NULL, NOW()),
  ('SMH-DB-602', '2K Wired Video Doorbell', 'Wide-angle HDR camera with person detection, two-way audio, and local chime support.', 'Smart Home', 149.99, NULL, NOW()),
  ('SMH-PL-603', 'Wi-Fi Smart Plug Mini (4-Pack)', 'Compact energy-monitoring plugs with Matter, scheduling, and voice assistant support.', 'Smart Home', 36.99, NULL, NOW()),
  ('SMH-VC-604', 'LiDAR Robot Vacuum & Mop', 'Precision room mapping, 4,000Pa suction, and auto-empty base compatibility.', 'Smart Home', 399.00, NULL, NOW())
ON CONFLICT (sku) DO UPDATE SET
  name = EXCLUDED.name,
  description = EXCLUDED.description,
  category = EXCLUDED.category,
  price = EXCLUDED.price;

-- Seed matching inventory rows linked dynamically by SKU.
INSERT INTO inventory_schema.inventory (product_id, version, available_qty, reserved_qty, updated_at)
SELECT
  p.id,
  0,
  s.qty,
  0,
  NOW()
FROM product_schema.products p
JOIN (
  VALUES
    ('ELC-HP-101', 42),
    ('ELC-KB-102', 30),
    ('ELC-MN-103', 18),
    ('ELC-SS-104', 55),
    ('HOM-CF-201', 15),
    ('HOM-AF-202', 40),
    ('HOM-SK-203', 75),
    ('HOM-KN-204', 60),
    ('APP-SW-301', 50),
    ('APP-JK-302', 35),
    ('APP-SH-303', 48),
    ('APP-BP-304', 28),
    ('FIT-DB-401', 12),
    ('FIT-YM-402', 65),
    ('FIT-BT-403', 110),
    ('FIT-LT-404', 44),
    ('BKS-SD-501', 80),
    ('BKS-PN-502', 95),
    ('BKS-NB-503', 140),
    ('BKS-DL-504', 32),
    ('SMH-TH-601', 25),
    ('SMH-DB-602', 22),
    ('SMH-PL-603', 90),
    ('SMH-VC-604', 10)
) AS s(sku, qty) ON p.sku = s.sku
ON CONFLICT (product_id) DO NOTHING;

-- Quick verification output
SELECT category, COUNT(*) AS products
FROM product_schema.products
GROUP BY category
ORDER BY category;
