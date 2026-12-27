-- Shilp Phase 5: template registry (Showcase templates + theme preferences).
--
-- Flyway is still DISABLED (see V9 header for the preconditions: backup,
-- baseline, ddl-auto=validate). Hibernate ddl-auto=update creates these
-- tables automatically in dev and TemplateSeeder inserts the same seed
-- rows idempotently. Against an existing database, apply this file
-- manually once (psql "$DATABASE_URL" -f V12...sql) after a backup; it is
-- idempotent (IF NOT EXISTS / ON CONFLICT DO NOTHING) and safe to re-run,
-- and safe under Flyway on a fresh database once V9/V11 have run.
--
-- Model: `templates` is the registry of trusted frontend components
-- (metadata only -- no user/seller code is stored or executed);
-- `template_versions` is append-only publish history;
-- `user_template_preferences` is each user's chosen template + theme.
-- `portfolios.template_key` (V11) remains the publication state and is
-- kept in sync on selection; the two only diverge when publish falls
-- back to showcase-default for an archived/removed template.
-- Billing/entitlements are Phase 6: premium templates are seeded
-- PUBLISHED for catalogue/preview, but selection/publish stay gated.

CREATE TABLE IF NOT EXISTS templates (
    id UUID PRIMARY KEY,
    template_key VARCHAR(100) NOT NULL UNIQUE
        CHECK (template_key ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    name VARCHAR(150) NOT NULL,
    category VARCHAR(100),
    description TEXT,
    preview_image_url VARCHAR(1000),
    pricing_type VARCHAR(20) NOT NULL DEFAULT 'FREE'
        CHECK (pricing_type IN ('FREE', 'ONE_TIME', 'SUBSCRIPTION')),
    price_amount DECIMAL(12, 2)
        CHECK (price_amount IS NULL OR price_amount >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT'
        CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    version INTEGER NOT NULL DEFAULT 1,
    compatibility VARCHAR(255),
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
-- In case Hibernate created the table first without the unique constraint.
CREATE UNIQUE INDEX IF NOT EXISTS ux_templates_template_key ON templates (template_key);
CREATE INDEX IF NOT EXISTS ix_templates_status_sort ON templates (status, sort_order);

CREATE TABLE IF NOT EXISTS template_versions (
    id UUID PRIMARY KEY,
    template_id UUID NOT NULL REFERENCES templates(id) ON DELETE CASCADE,
    version INTEGER NOT NULL,
    changelog TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (template_id, version)
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_template_versions_template_version
    ON template_versions (template_id, version);
CREATE INDEX IF NOT EXISTS ix_template_versions_template
    ON template_versions (template_id, version DESC);

CREATE TABLE IF NOT EXISTS user_template_preferences (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
    template_key VARCHAR(100) NOT NULL,
    theme_accent VARCHAR(30) NOT NULL DEFAULT 'ink'
        CHECK (theme_accent IN ('ink', 'teal', 'amber', 'crimson', 'forest', 'slate')),
    theme_mode VARCHAR(30) NOT NULL DEFAULT 'auto'
        CHECK (theme_mode IN ('auto', 'light', 'dark')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_user_template_preferences_user
    ON user_template_preferences (user_id);

-- Seed catalogue: 3 free + 2 premium (previewable now, purchasable in
-- Phase 6). Existing rows are never overwritten (admin edits win).
INSERT INTO templates (id, template_key, name, category, description,
                       preview_image_url, pricing_type, price_amount, currency,
                       status, version, compatibility, sort_order)
VALUES
    (gen_random_uuid(), 'showcase-default', 'Showcase Default', 'Signature',
     'The original Shilp Showcase design: a bold, sectioned portfolio with featured projects, experience, skills and contact.',
     NULL, 'FREE', NULL, 'INR', 'PUBLISHED', 1, 'Showcase sections v1', 1),
    (gen_random_uuid(), 'minimal-developer', 'Minimal Developer', 'Minimal',
     'A clean, text-first layout that puts your work and words front and centre with minimal decoration.',
     NULL, 'FREE', NULL, 'INR', 'PUBLISHED', 1, 'Showcase sections v1', 2),
    (gen_random_uuid(), 'modern-professional', 'Modern Professional', 'Professional',
     'A polished corporate layout with clear hierarchy, suited to job applications and client work.',
     NULL, 'FREE', NULL, 'INR', 'PUBLISHED', 1, 'Showcase sections v1', 3),
    (gen_random_uuid(), 'editorial', 'Editorial', 'Editorial',
     'A magazine-inspired layout with large typography and generous whitespace. One-time purchase template.',
     NULL, 'ONE_TIME', 499.00, 'INR', 'PUBLISHED', 1, 'Showcase sections v1', 4),
    (gen_random_uuid(), 'technical-engineer', 'Technical Engineer', 'Technical',
     'A dense, detail-forward layout for engineers: projects, stack and achievements at a glance. Subscription template.',
     NULL, 'SUBSCRIPTION', 199.00, 'INR', 'PUBLISHED', 1, 'Showcase sections v1', 5)
ON CONFLICT (template_key) DO NOTHING;

INSERT INTO template_versions (id, template_id, version, changelog)
SELECT gen_random_uuid(), t.id, t.version, 'Initial release'
FROM templates t
WHERE t.template_key IN ('showcase-default', 'minimal-developer',
                         'modern-professional', 'editorial', 'technical-engineer')
ON CONFLICT (template_id, version) DO NOTHING;
