-- Catalog fixtures for the PetVibe school demonstration.
-- Flyway runs this once. Existing products with the same name are left intact.
-- IDs come from identity sequences; no accounts or passwords are seeded.
DO $demo$
DECLARE
    item RECORD;
    category_label TEXT;
    category_key BIGINT;
    supplier_key BIGINT;
    product_key BIGINT;
    pet_key BIGINT;
BEGIN
    FOREACH category_label IN ARRAY ARRAY[
        'Chó cảnh', 'Mèo cảnh', 'Thức ăn cho chó', 'Thức ăn cho mèo',
        'Phụ kiện', 'Vệ sinh và chăm sóc'
    ] LOOP
        IF NOT EXISTS (SELECT 1 FROM categories WHERE name = category_label) THEN
            INSERT INTO categories(name) VALUES (category_label);
        END IF;
    END LOOP;

    SELECT id INTO supplier_key FROM suppliers
    WHERE name = 'PetVibe Demo' ORDER BY id LIMIT 1;
    IF supplier_key IS NULL THEN
        INSERT INTO suppliers(name, contact_info, address)
        VALUES ('PetVibe Demo', 'Nhà cung cấp giả lập phục vụ báo cáo đồ án', 'Địa chỉ giả lập')
        RETURNING id INTO supplier_key;
    END IF;

    FOR item IN
        SELECT * FROM (VALUES
            ('Chó cảnh', 'pet', 'Corgi Bông', 8500000, 1, 'Pembroke Welsh Corgi', '3 tháng', 'male', 'Vàng trắng', 4.20),
            ('Chó cảnh', 'pet', 'Poodle Nâu', 5500000, 1, 'Toy Poodle', '4 tháng', 'female', 'Nâu', 2.10),
            ('Chó cảnh', 'pet', 'Golden Nắng', 7500000, 1, 'Golden Retriever', '3 tháng', 'male', 'Vàng kem', 7.00),
            ('Mèo cảnh', 'pet', 'Mèo Anh Mây', 6500000, 1, 'British Shorthair', '4 tháng', 'female', 'Xám xanh', 2.30),
            ('Mèo cảnh', 'pet', 'Mèo Ragdoll Mochi', 12000000, 1, 'Ragdoll', '5 tháng', 'male', 'Trắng kem', 3.00),
            ('Mèo cảnh', 'pet', 'Mèo Mướp Mít', 1200000, 1, 'Mèo mướp', '3 tháng', 'female', 'Vằn nâu', 1.50),
            ('Thức ăn cho chó', 'food', 'Hạt cho chó con 1 kg', 185000, 40, NULL, NULL, NULL, NULL, NULL),
            ('Thức ăn cho chó', 'food', 'Hạt cho chó trưởng thành 2 kg', 325000, 30, NULL, NULL, NULL, NULL, NULL),
            ('Thức ăn cho chó', 'food', 'Pate thịt bò cho chó 400 g', 45000, 60, NULL, NULL, NULL, NULL, NULL),
            ('Thức ăn cho chó', 'food', 'Bánh thưởng gà cho chó 100 g', 65000, 50, NULL, NULL, NULL, NULL, NULL),
            ('Thức ăn cho mèo', 'food', 'Hạt cá hồi cho mèo 1 kg', 195000, 45, NULL, NULL, NULL, NULL, NULL),
            ('Thức ăn cho mèo', 'food', 'Hạt cho mèo con 400 g', 85000, 55, NULL, NULL, NULL, NULL, NULL),
            ('Thức ăn cho mèo', 'food', 'Pate cá ngừ cho mèo 85 g', 25000, 100, NULL, NULL, NULL, NULL, NULL),
            ('Thức ăn cho mèo', 'food', 'Súp thưởng cho mèo hộp 20 thanh', 125000, 35, NULL, NULL, NULL, NULL, NULL),
            ('Phụ kiện', 'accessory', 'Vòng cổ chuông cho mèo', 45000, 40, NULL, NULL, NULL, NULL, NULL),
            ('Phụ kiện', 'accessory', 'Dây dắt thú cưng 1.5 m', 95000, 30, NULL, NULL, NULL, NULL, NULL),
            ('Phụ kiện', 'accessory', 'Bát ăn inox chống trượt', 65000, 50, NULL, NULL, NULL, NULL, NULL),
            ('Phụ kiện', 'accessory', 'Đệm ngủ thú cưng size M', 245000, 20, NULL, NULL, NULL, NULL, NULL),
            ('Phụ kiện', 'accessory', 'Balo vận chuyển thú cưng', 385000, 15, NULL, NULL, NULL, NULL, NULL),
            ('Phụ kiện', 'accessory', 'Cần câu lông vũ cho mèo', 35000, 60, NULL, NULL, NULL, NULL, NULL),
            ('Vệ sinh và chăm sóc', 'accessory', 'Cát đậu nành cho mèo 6 lít', 135000, 35, NULL, NULL, NULL, NULL, NULL),
            ('Vệ sinh và chăm sóc', 'accessory', 'Sữa tắm thú cưng 250 ml', 115000, 30, NULL, NULL, NULL, NULL, NULL),
            ('Vệ sinh và chăm sóc', 'accessory', 'Lược chải lông tự làm sạch', 75000, 40, NULL, NULL, NULL, NULL, NULL),
            ('Vệ sinh và chăm sóc', 'accessory', 'Túi vệ sinh thú cưng 6 cuộn', 45000, 50, NULL, NULL, NULL, NULL, NULL)
        ) AS catalog(category_name, kind, title, price, stock, breed, age, gender, color, weight)
    LOOP
        -- Reuse a category, but never modify existing products or stock.
        IF EXISTS (SELECT 1 FROM products WHERE name = item.title) THEN
            CONTINUE;
        END IF;
        SELECT id INTO STRICT category_key FROM categories
        WHERE name = item.category_name ORDER BY id LIMIT 1;

        INSERT INTO products(category_id, product_type, name, description, price, stock_quantity, is_active)
        VALUES (category_key, item.kind, item.title,
                '[Dữ liệu mẫu đồ án] ' || item.title || '. Sản phẩm minh họa để thử giỏ hàng và đặt hàng; thông tin và giá chỉ phục vụ demo.',
                item.price, item.stock, TRUE)
        RETURNING id INTO product_key;

        INSERT INTO inventory_movements(product_id, quantity_change, quantity_before, quantity_after, reason, reference)
        VALUES (product_key, item.stock, 0, item.stock, 'Nhập tồn kho mẫu cho đồ án', 'demo-catalog-v1');

        IF item.kind = 'pet' THEN
            INSERT INTO pets(product_id, supplier_id, breed, age, gender, color, weight, vaccination_status, status)
            VALUES (product_key, supplier_key, item.breed, item.age, item.gender, item.color, item.weight,
                    'Hồ sơ giả lập cho đồ án', 'available')
            RETURNING id INTO pet_key;
            INSERT INTO pet_health_records(pet_id, record_date, record_type, description, vet_name)
            VALUES (pet_key, CURRENT_DATE, 'Khám tổng quát mẫu',
                    'Dữ liệu giả lập phục vụ báo cáo, không phải hồ sơ khám bệnh thực tế.', 'Bác sĩ demo');
        END IF;
    END LOOP;

    INSERT INTO coupons(code, discount_type, discount_value, min_subtotal, starts_at, ends_at, usage_limit)
    VALUES
        ('DEMO10', 'percent', 10, 200000, CURRENT_TIMESTAMP - INTERVAL '1 day', CURRENT_TIMESTAMP + INTERVAL '365 days', 100),
        ('DEMO50K', 'fixed', 50000, 500000, CURRENT_TIMESTAMP - INTERVAL '1 day', CURRENT_TIMESTAMP + INTERVAL '365 days', 100)
    ON CONFLICT (code) DO NOTHING;
END;
$demo$;
