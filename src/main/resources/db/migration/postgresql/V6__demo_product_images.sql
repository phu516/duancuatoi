-- Attach the bundled, name-matched demo product images to the seeded catalog.
UPDATE products AS p
SET image_url = assets.image_url
FROM (VALUES
    ('Corgi Bông', '/images/products/corgi-bong.webp'),
    ('Poodle Nâu', '/images/products/poodle-nau.webp'),
    ('Golden Nắng', '/images/products/golden-nang.webp'),
    ('Mèo Anh Mây', '/images/products/meo-anh-may.webp'),
    ('Mèo Ragdoll Mochi', '/images/products/meo-ragdoll-mochi.webp'),
    ('Mèo Mướp Mít', '/images/products/meo-muop-mit.webp'),
    ('Hạt cho chó con 1 kg', '/images/products/hat-cho-cho-con-1kg.webp'),
    ('Hạt cho chó trưởng thành 2 kg', '/images/products/hat-cho-cho-truong-thanh-2kg.webp'),
    ('Pate thịt bò cho chó 400 g', '/images/products/pate-thit-bo-cho-cho-400g.webp'),
    ('Bánh thưởng gà cho chó 100 g', '/images/products/banh-thuong-ga-cho-cho-100g.webp'),
    ('Hạt cá hồi cho mèo 1 kg', '/images/products/hat-ca-hoi-cho-meo-1kg.webp'),
    ('Hạt cho mèo con 400 g', '/images/products/hat-cho-meo-con-400g.webp'),
    ('Pate cá ngừ cho mèo 85 g', '/images/products/pate-ca-ngu-cho-meo-85g.webp'),
    ('Súp thưởng cho mèo hộp 20 thanh', '/images/products/soup-thuong-cho-meo-20-thanh.webp'),
    ('Vòng cổ chuông cho mèo', '/images/products/vong-co-chuong-cho-meo.webp'),
    ('Dây dắt thú cưng 1.5 m', '/images/products/day-dat-thu-cung-15m.webp'),
    ('Bát ăn inox chống trượt', '/images/products/bat-an-inox-chong-truot.webp'),
    ('Đệm ngủ thú cưng size M', '/images/products/dem-ngu-thu-cung-size-m.webp'),
    ('Balo vận chuyển thú cưng', '/images/products/balo-van-chuyen-thu-cung.webp'),
    ('Cần câu lông vũ cho mèo', '/images/products/can-cau-long-vu-cho-meo.webp'),
    ('Cát đậu nành cho mèo 6 lít', '/images/products/cat-dau-nanh-cho-meo-6-lit.webp'),
    ('Sữa tắm thú cưng 250 ml', '/images/products/sua-tam-thu-cung-250ml.webp'),
    ('Lược chải lông tự làm sạch', '/images/products/luoc-chai-long-tu-lam-sach.webp'),
    ('Túi vệ sinh thú cưng 6 cuộn', '/images/products/tui-ve-sinh-thu-cung-6-cuon.webp')
) AS assets(product_name, image_url)
WHERE p.name = assets.product_name;
