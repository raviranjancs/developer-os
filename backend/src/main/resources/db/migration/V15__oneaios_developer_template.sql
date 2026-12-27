-- Shilp Phase 9: OneAIOS Developer template (free).
-- Flyway still DISABLED (see V12 header): TemplateSeeder inserts this row
-- idempotently on startup for Hibernate-created databases. Against an
-- existing database this file may be applied manually once after a backup;
-- it is idempotent (ON CONFLICT DO NOTHING) and Flyway-safe on fresh DBs.

INSERT INTO templates (id, template_key, name, category, description,
                       preview_image_url, pricing_type, price_amount, currency,
                       status, version, compatibility, sort_order)
VALUES
    (gen_random_uuid(), 'oneaios-developer', 'OneAIOS Developer', 'Developer',
     'Dark developer panels with numbered mono sections and a terminal motif, inspired by the original OneAIOS portfolio.',
     NULL, 'FREE', NULL, 'INR', 'PUBLISHED', 1, 'Showcase sections v1', 6)
ON CONFLICT (template_key) DO NOTHING;

INSERT INTO template_versions (id, template_id, version, changelog)
SELECT gen_random_uuid(), t.id, t.version, 'Initial release'
FROM templates t
WHERE t.template_key = 'oneaios-developer'
ON CONFLICT (template_id, version) DO NOTHING;
