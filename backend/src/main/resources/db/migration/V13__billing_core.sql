-- Shilp Phase 6: billing core (entitlements, transactions, subscriptions,
-- plans, coupons, webhook events).
--
-- Flyway is still DISABLED (see V9/V12 headers). Hibernate
-- ddl-auto=update creates these tables automatically in dev and
-- BillingPlanSeeder seeds the pro-monthly plan idempotently. Against an
-- existing database, apply this file manually once
-- (psql "$DATABASE_URL" -f V13__billing_core.sql) after a backup; it is
-- idempotent (IF NOT EXISTS / ON CONFLICT DO NOTHING) and safe to
-- re-run, and safe under Flyway on a fresh database once V9/V11/V12
-- have run. See docs/BILLING.md.
--
-- Money: amounts are MINOR units (paise/cents) as BIGINT here and in
-- the API (amountMinor). Template prices stay MAJOR units in
-- templates.price_amount (499.00 INR) and are converted server-side.
-- Entitlements are granted only from signature-verified webhooks or
-- audited super-admin grants; webhook_events unique (provider,
-- event_id) is the replay guard.

CREATE TABLE IF NOT EXISTS subscription_plans (
    id UUID PRIMARY KEY,
    plan_key VARCHAR(100) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    amount_minor BIGINT NOT NULL CHECK (amount_minor >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    interval VARCHAR(20) NOT NULL DEFAULT 'MONTH'
        CHECK (interval IN ('MONTH')),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_subscription_plans_plan_key
    ON subscription_plans (plan_key);

CREATE TABLE IF NOT EXISTS transactions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    provider VARCHAR(30) NOT NULL,
    provider_order_id VARCHAR(200),
    provider_payment_id VARCHAR(200),
    provider_subscription_id VARCHAR(200),
    amount_minor BIGINT NOT NULL CHECK (amount_minor >= 0),
    currency VARCHAR(3) NOT NULL DEFAULT 'INR',
    status VARCHAR(20) NOT NULL DEFAULT 'CREATED'
        CHECK (status IN ('CREATED', 'PAID', 'FAILED', 'REFUNDED')),
    purpose VARCHAR(30) NOT NULL
        CHECK (purpose IN ('TEMPLATE_PURCHASE', 'SUBSCRIPTION')),
    template_key VARCHAR(100),
    plan_key VARCHAR(100),
    coupon_code VARCHAR(50),
    idempotency_key VARCHAR(200) NOT NULL UNIQUE,
    webhook_ref VARCHAR(200),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_transactions_idempotency_key
    ON transactions (idempotency_key);
CREATE INDEX IF NOT EXISTS ix_transactions_user_created
    ON transactions (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_transactions_provider_order
    ON transactions (provider, provider_order_id);
CREATE INDEX IF NOT EXISTS ix_transactions_provider_payment
    ON transactions (provider, provider_payment_id);
CREATE INDEX IF NOT EXISTS ix_transactions_provider_subscription
    ON transactions (provider, provider_subscription_id);

CREATE TABLE IF NOT EXISTS entitlements (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    -- NULL = plan-level subscription entitlement row; subscription
    -- templates are entitled via the active subscription check.
    template_key VARCHAR(100),
    source VARCHAR(30) NOT NULL
        CHECK (source IN ('ONE_TIME_PURCHASE', 'SUBSCRIPTION', 'ADMIN_GRANT')),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
        CHECK (status IN ('ACTIVE', 'REVOKED', 'EXPIRED')),
    granted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- NULL = permanent (one-time purchase).
    expires_at TIMESTAMPTZ,
    transaction_id UUID REFERENCES transactions(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ix_entitlements_user_template_status
    ON entitlements (user_id, template_key, status);
CREATE INDEX IF NOT EXISTS ix_entitlements_user_granted
    ON entitlements (user_id, granted_at DESC);
CREATE INDEX IF NOT EXISTS ix_entitlements_transaction
    ON entitlements (transaction_id);

CREATE TABLE IF NOT EXISTS subscriptions (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    plan_key VARCHAR(100) NOT NULL,
    provider VARCHAR(30) NOT NULL,
    provider_subscription_id VARCHAR(200),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE'
        CHECK (status IN ('ACTIVE', 'PAST_DUE', 'CANCELLED', 'EXPIRED')),
    current_period_start TIMESTAMPTZ,
    current_period_end TIMESTAMPTZ,
    cancel_at_period_end BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS ix_subscriptions_user_created
    ON subscriptions (user_id, created_at DESC);
CREATE INDEX IF NOT EXISTS ix_subscriptions_provider_subscription
    ON subscriptions (provider, provider_subscription_id);

CREATE TABLE IF NOT EXISTS coupons (
    id UUID PRIMARY KEY,
    code VARCHAR(50) NOT NULL UNIQUE,
    percent_off INTEGER CHECK (percent_off IS NULL OR (percent_off >= 1 AND percent_off <= 100)),
    amount_off_minor BIGINT CHECK (amount_off_minor IS NULL OR amount_off_minor > 0),
    currency VARCHAR(3),
    max_redemptions INTEGER CHECK (max_redemptions IS NULL OR max_redemptions >= 1),
    redeemed_count INTEGER NOT NULL DEFAULT 0,
    expires_at TIMESTAMPTZ,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((percent_off IS NULL) <> (amount_off_minor IS NULL))
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_coupons_code ON coupons (code);

CREATE TABLE IF NOT EXISTS webhook_events (
    id UUID PRIMARY KEY,
    provider VARCHAR(30) NOT NULL,
    event_id VARCHAR(200) NOT NULL,
    event_type VARCHAR(100),
    status VARCHAR(20) NOT NULL DEFAULT 'PROCESSED'
        CHECK (status IN ('PROCESSED', 'IGNORED', 'FAILED')),
    processed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (provider, event_id)
);
CREATE UNIQUE INDEX IF NOT EXISTS ux_webhook_events_provider_event
    ON webhook_events (provider, event_id);

-- Seed the subscription plan: Pro Monthly, ₹199/mo = 19900 paise.
-- Existing rows are never overwritten (operator edits win).
INSERT INTO subscription_plans (id, plan_key, name, amount_minor, currency,
                                interval, active)
VALUES (gen_random_uuid(), 'pro-monthly', 'Pro Monthly', 19900, 'INR',
        'MONTH', TRUE)
ON CONFLICT (plan_key) DO NOTHING;
