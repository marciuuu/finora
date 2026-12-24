-- Idempotent seed of the 8 initial system categories (is_system = TRUE, user_id = NULL)

INSERT INTO categories (id, user_id, name, slug, type, icon_key, is_system)
VALUES
    ('10000000-0000-4000-8000-000000000001', NULL, 'Alimentação',   'alimentacao',   'EXPENSE', 'utensils',    TRUE),
    ('10000000-0000-4000-8000-000000000002', NULL, 'Transporte',    'transporte',    'EXPENSE', 'car',         TRUE),
    ('10000000-0000-4000-8000-000000000003', NULL, 'Moradia',       'moradia',       'EXPENSE', 'home',        TRUE),
    ('10000000-0000-4000-8000-000000000004', NULL, 'Saúde',         'saude',         'EXPENSE', 'heart-pulse', TRUE),
    ('10000000-0000-4000-8000-000000000005', NULL, 'Lazer',         'lazer',         'EXPENSE', 'film',        TRUE),
    ('10000000-0000-4000-8000-000000000006', NULL, 'Educação',      'educacao',      'EXPENSE', 'book-open',   TRUE),
    ('10000000-0000-4000-8000-000000000007', NULL, 'Salário/Renda', 'salario-renda', 'INCOME',  'wallet',      TRUE),
    ('10000000-0000-4000-8000-000000000008', NULL, 'Outros',        'outros',        'BOTH',    'tag',         TRUE)
ON CONFLICT DO NOTHING;
