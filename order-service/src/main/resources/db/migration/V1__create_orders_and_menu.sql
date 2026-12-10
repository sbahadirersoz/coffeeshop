CREATE TABLE menu_items (
    id    UUID         PRIMARY KEY,
    name  VARCHAR(60)  NOT NULL UNIQUE,
    price NUMERIC(8,2) NOT NULL CHECK (price >= 0)
);

CREATE TABLE orders (
    id              UUID        PRIMARY KEY,
    table_no        INT         NOT NULL,
    waiter_id       UUID        NOT NULL,
    waiter_username VARCHAR(12) NOT NULL,
    status          VARCHAR(20) NOT NULL,
    version         BIGINT      NOT NULL
);

-- name and unit_price are copied from menu_items when the order is placed,
-- so a later price change does not rewrite old orders
CREATE TABLE order_lines (
    order_id     UUID         NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    line_no      INT          NOT NULL,
    menu_item_id UUID         NOT NULL REFERENCES menu_items (id),
    name         VARCHAR(60)  NOT NULL,
    unit_price   NUMERIC(8,2) NOT NULL,
    quantity     INT          NOT NULL CHECK (quantity > 0),
    PRIMARY KEY (order_id, line_no)
);

-- fixed ids so order.http and tests can use them
INSERT INTO menu_items (id, name, price) VALUES
    ('00000000-0000-0000-0000-000000000001', 'Espresso',       60.00),
    ('00000000-0000-0000-0000-000000000002', 'Americano',      75.00),
    ('00000000-0000-0000-0000-000000000003', 'Latte',          90.00),
    ('00000000-0000-0000-0000-000000000004', 'Cappuccino',     90.00),
    ('00000000-0000-0000-0000-000000000005', 'Turkish Coffee', 70.00),
    ('00000000-0000-0000-0000-000000000006', 'Cheesecake',    120.00);
