-- Food Delivery System - Database Initialization
-- All services share one PostgreSQL instance (separate schemas per service)

-- ─── Users ────────────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS users (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(100) NOT NULL,
    email       VARCHAR(150) NOT NULL UNIQUE,
    password    VARCHAR(255) NOT NULL,
    phone       VARCHAR(20),
    role        VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER',
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS addresses (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES users(id),
    label       VARCHAR(50),
    street      VARCHAR(255) NOT NULL,
    city        VARCHAR(100) NOT NULL,
    state       VARCHAR(100),
    pincode     VARCHAR(20) NOT NULL,
    latitude    DECIMAL(10,8),
    longitude   DECIMAL(11,8),
    is_default  BOOLEAN NOT NULL DEFAULT FALSE
);

-- ─── Restaurants ──────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS restaurants (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(150) NOT NULL,
    description     TEXT,
    phone           VARCHAR(20),
    email           VARCHAR(150),
    street          VARCHAR(255),
    city            VARCHAR(100),
    state           VARCHAR(100),
    pincode         VARCHAR(20),
    latitude        DECIMAL(10,8),
    longitude       DECIMAL(11,8),
    cuisine_type    VARCHAR(100),
    is_active       BOOLEAN NOT NULL DEFAULT TRUE,
    rating          DECIMAL(3,2) DEFAULT 0.0,
    total_ratings   INT DEFAULT 0,
    opening_time    TIME,
    closing_time    TIME,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS categories (
    id              BIGSERIAL PRIMARY KEY,
    restaurant_id   BIGINT NOT NULL REFERENCES restaurants(id),
    name            VARCHAR(100) NOT NULL,
    display_order   INT DEFAULT 0
);

CREATE TABLE IF NOT EXISTS menu_items (
    id              BIGSERIAL PRIMARY KEY,
    restaurant_id   BIGINT NOT NULL REFERENCES restaurants(id),
    category_id     BIGINT REFERENCES categories(id),
    name            VARCHAR(150) NOT NULL,
    description     TEXT,
    price           DECIMAL(10,2) NOT NULL,
    image_url       VARCHAR(500),
    is_available    BOOLEAN NOT NULL DEFAULT TRUE,
    is_veg          BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

-- ─── Inventory ────────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS inventory (
    id              BIGSERIAL PRIMARY KEY,
    menu_item_id    BIGINT NOT NULL REFERENCES menu_items(id) UNIQUE,
    restaurant_id   BIGINT NOT NULL REFERENCES restaurants(id),
    quantity        INT NOT NULL DEFAULT 0,
    reserved        INT NOT NULL DEFAULT 0,
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

-- ─── Orders ───────────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS orders (
    id              BIGSERIAL PRIMARY KEY,
    event_id        UUID NOT NULL UNIQUE,            -- idempotency key
    user_id         BIGINT NOT NULL REFERENCES users(id),
    restaurant_id   BIGINT NOT NULL REFERENCES restaurants(id),
    delivery_address_id BIGINT REFERENCES addresses(id),
    status          VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    total_amount    DECIMAL(10,2) NOT NULL,
    delivery_fee    DECIMAL(10,2) DEFAULT 0.00,
    coupon_code     VARCHAR(50),
    discount        DECIMAL(10,2) DEFAULT 0.00,
    special_notes   TEXT,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS order_items (
    id              BIGSERIAL PRIMARY KEY,
    order_id        BIGINT NOT NULL REFERENCES orders(id),
    menu_item_id    BIGINT NOT NULL REFERENCES menu_items(id),
    food_name       VARCHAR(150) NOT NULL,
    quantity        INT NOT NULL,
    unit_price      DECIMAL(10,2) NOT NULL,
    subtotal        DECIMAL(10,2) NOT NULL
);

CREATE TABLE IF NOT EXISTS coupons (
    id              BIGSERIAL PRIMARY KEY,
    code            VARCHAR(50) NOT NULL UNIQUE,
    discount_type   VARCHAR(20) NOT NULL,            -- PERCENT | FLAT
    discount_value  DECIMAL(10,2) NOT NULL,
    min_order_value DECIMAL(10,2) DEFAULT 0.00,
    max_discount    DECIMAL(10,2),
    valid_from      TIMESTAMP NOT NULL,
    valid_to        TIMESTAMP NOT NULL,
    is_active       BOOLEAN NOT NULL DEFAULT TRUE
);

-- ─── Payments ─────────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS payments (
    id                  BIGSERIAL PRIMARY KEY,
    order_id            BIGINT NOT NULL REFERENCES orders(id) UNIQUE,
    event_id            UUID NOT NULL UNIQUE,            -- idempotency key
    user_id             BIGINT,
    restaurant_id       BIGINT,
    delivery_address_id BIGINT,
    amount              DECIMAL(10,2) NOT NULL,
    method              VARCHAR(50),                     -- MOCK | RAZORPAY | CARD | UPI | COD
    gateway_order_id    VARCHAR(255),                    -- Razorpay order_id (rzp_order_xxx)
    gateway_payment_id  VARCHAR(255),                    -- Razorpay payment_id (pay_xxx)
    status              VARCHAR(50) NOT NULL DEFAULT 'PENDING',  -- PENDING | PROCESSING | PENDING_USER | COMPLETED | FAILED
    failure_reason      VARCHAR(500),
    retry_count         INT NOT NULL DEFAULT 0,
    created_at          TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMP NOT NULL DEFAULT NOW()
);

-- ─── Delivery ─────────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS drivers (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT NOT NULL REFERENCES users(id),
    vehicle_type    VARCHAR(50),
    vehicle_number  VARCHAR(30),
    is_available    BOOLEAN NOT NULL DEFAULT TRUE,
    current_lat     DECIMAL(10,8),
    current_lng     DECIMAL(11,8),
    rating          DECIMAL(3,2) DEFAULT 0.0,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS deliveries (
    id              BIGSERIAL PRIMARY KEY,
    order_id        BIGINT NOT NULL REFERENCES orders(id) UNIQUE,
    driver_id       BIGINT REFERENCES drivers(id),
    status          VARCHAR(50) NOT NULL DEFAULT 'SEARCHING',
    pickup_lat      DECIMAL(10,8),
    pickup_lng      DECIMAL(11,8),
    drop_lat        DECIMAL(10,8),
    drop_lng        DECIMAL(11,8),
    estimated_minutes INT,
    assigned_at     TIMESTAMP,
    picked_up_at    TIMESTAMP,
    delivered_at    TIMESTAMP,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

-- ─── Notifications ────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS notifications (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT NOT NULL REFERENCES users(id),
    order_id        BIGINT REFERENCES orders(id),
    type            VARCHAR(50) NOT NULL,            -- EMAIL | SMS | PUSH
    subject         VARCHAR(255),
    message         TEXT NOT NULL,
    status          VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    sent_at         TIMESTAMP,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

-- ─── Analytics ────────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS analytics_events (
    id              BIGSERIAL PRIMARY KEY,
    event_id        UUID NOT NULL UNIQUE,
    event_type      VARCHAR(100) NOT NULL,
    order_id        BIGINT,
    user_id         BIGINT,
    restaurant_id   BIGINT,
    amount          DECIMAL(10,2),
    payload         JSONB,
    occurred_at     TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS daily_revenue (
    id              BIGSERIAL PRIMARY KEY,
    date            DATE NOT NULL,
    restaurant_id   BIGINT REFERENCES restaurants(id),
    total_orders    INT DEFAULT 0,
    total_revenue   DECIMAL(12,2) DEFAULT 0.00,
    UNIQUE(date, restaurant_id)
);

-- ─── Audit Logs ───────────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS audit_logs (
    id              BIGSERIAL PRIMARY KEY,
    service         VARCHAR(100) NOT NULL,
    event_type      VARCHAR(100) NOT NULL,
    entity_id       VARCHAR(100),
    payload         JSONB,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

-- ─── Idempotency Store ────────────────────────────────────────────────────

CREATE TABLE IF NOT EXISTS processed_events (
    id              BIGSERIAL PRIMARY KEY,
    event_id        UUID NOT NULL,
    consumer_group  VARCHAR(100) NOT NULL,
    processed_at    TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE(event_id, consumer_group)
);

-- ─── Seed Data ────────────────────────────────────────────────────────────

INSERT INTO restaurants (name, description, phone, cuisine_type, street, city, pincode, is_active, rating)
VALUES
  ('The Spice House', 'Authentic Indian cuisine', '9876543210', 'Indian', '12 MG Road', 'Hyderabad', '500001', true, 4.5),
  ('Pizza Palace', 'Wood-fired pizzas', '9876543211', 'Italian', '45 Jubilee Hills', 'Hyderabad', '500033', true, 4.2),
  ('Burger Barn', 'Gourmet burgers', '9876543212', 'American', '7 Banjara Hills', 'Hyderabad', '500034', true, 4.3)
ON CONFLICT DO NOTHING;

INSERT INTO categories (restaurant_id, name, display_order)
SELECT id, 'Starters', 1 FROM restaurants WHERE name = 'The Spice House' ON CONFLICT DO NOTHING;
INSERT INTO categories (restaurant_id, name, display_order)
SELECT id, 'Main Course', 2 FROM restaurants WHERE name = 'The Spice House' ON CONFLICT DO NOTHING;
INSERT INTO categories (restaurant_id, name, display_order)
SELECT id, 'Pizzas', 1 FROM restaurants WHERE name = 'Pizza Palace' ON CONFLICT DO NOTHING;
INSERT INTO categories (restaurant_id, name, display_order)
SELECT id, 'Burgers', 1 FROM restaurants WHERE name = 'Burger Barn' ON CONFLICT DO NOTHING;

INSERT INTO menu_items (restaurant_id, category_id, name, price, is_available, is_veg)
SELECT r.id, c.id, 'Paneer Tikka', 280.00, true, true
FROM restaurants r JOIN categories c ON c.restaurant_id = r.id AND c.name = 'Starters'
WHERE r.name = 'The Spice House' ON CONFLICT DO NOTHING;

INSERT INTO menu_items (restaurant_id, category_id, name, price, is_available, is_veg)
SELECT r.id, c.id, 'Butter Chicken', 380.00, true, false
FROM restaurants r JOIN categories c ON c.restaurant_id = r.id AND c.name = 'Main Course'
WHERE r.name = 'The Spice House' ON CONFLICT DO NOTHING;

INSERT INTO menu_items (restaurant_id, category_id, name, price, is_available, is_veg)
SELECT r.id, c.id, 'Margherita Pizza', 350.00, true, true
FROM restaurants r JOIN categories c ON c.restaurant_id = r.id AND c.name = 'Pizzas'
WHERE r.name = 'Pizza Palace' ON CONFLICT DO NOTHING;

INSERT INTO menu_items (restaurant_id, category_id, name, price, is_available, is_veg)
SELECT r.id, c.id, 'Classic Beef Burger', 299.00, true, false
FROM restaurants r JOIN categories c ON c.restaurant_id = r.id AND c.name = 'Burgers'
WHERE r.name = 'Burger Barn' ON CONFLICT DO NOTHING;

-- Seed inventory
INSERT INTO inventory (menu_item_id, restaurant_id, quantity)
SELECT m.id, m.restaurant_id, 50
FROM menu_items m
ON CONFLICT (menu_item_id) DO NOTHING;

-- Seed coupon
INSERT INTO coupons (code, discount_type, discount_value, min_order_value, valid_from, valid_to, is_active)
VALUES ('FIRST50', 'PERCENT', 50.00, 200.00, NOW(), NOW() + INTERVAL '30 days', true)
ON CONFLICT DO NOTHING;

-- Indexes for performance
CREATE INDEX IF NOT EXISTS idx_orders_user_id ON orders(user_id);
CREATE INDEX IF NOT EXISTS idx_orders_restaurant_id ON orders(restaurant_id);
CREATE INDEX IF NOT EXISTS idx_orders_status ON orders(status);
CREATE INDEX IF NOT EXISTS idx_payments_order_id ON payments(order_id);
CREATE INDEX IF NOT EXISTS idx_deliveries_order_id ON deliveries(order_id);
CREATE INDEX IF NOT EXISTS idx_deliveries_driver_id ON deliveries(driver_id);
CREATE INDEX IF NOT EXISTS idx_notifications_user_id ON notifications(user_id);
CREATE INDEX IF NOT EXISTS idx_analytics_events_type ON analytics_events(event_type);
CREATE INDEX IF NOT EXISTS idx_analytics_events_restaurant ON analytics_events(restaurant_id);
CREATE INDEX IF NOT EXISTS idx_processed_events_event_id ON processed_events(event_id);
