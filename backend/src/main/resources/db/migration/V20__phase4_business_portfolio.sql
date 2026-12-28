-- Phase 4 Business Portfolio (user-approved DB tables). Flyway disabled;
-- ddl-auto=update creates these from entities. Idempotent manual DDL.
CREATE TABLE IF NOT EXISTS business_portfolios (
 id UUID PRIMARY KEY, created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 owner_id UUID NOT NULL, slug VARCHAR(120) NOT NULL, name VARCHAR(200) NOT NULL,
 tagline VARCHAR(300), about TEXT, email VARCHAR(255), phone VARCHAR(50),
 whatsapp VARCHAR(50), address TEXT, map_embed_url VARCHAR(1000),
 hours_json TEXT, sections_json TEXT, published_snapshot TEXT, published_at TIMESTAMPTZ,
 CONSTRAINT ux_business_owner UNIQUE(owner_id), CONSTRAINT ux_business_slug UNIQUE(slug));
CREATE TABLE IF NOT EXISTS business_services (
 id UUID PRIMARY KEY, created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 business_id UUID NOT NULL, owner_id UUID NOT NULL, sort_order INT NOT NULL,
 title VARCHAR(200) NOT NULL, description TEXT, price_text VARCHAR(100));
CREATE TABLE IF NOT EXISTS business_products (
 id UUID PRIMARY KEY, created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 business_id UUID NOT NULL, owner_id UUID NOT NULL, sort_order INT NOT NULL,
 name VARCHAR(200) NOT NULL, description TEXT, price NUMERIC(12,2),
 currency VARCHAR(10), image_url VARCHAR(1000));
CREATE TABLE IF NOT EXISTS business_gallery (
 id UUID PRIMARY KEY, created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 business_id UUID NOT NULL, owner_id UUID NOT NULL, sort_order INT NOT NULL,
 image_url VARCHAR(1000) NOT NULL, caption VARCHAR(300));
CREATE TABLE IF NOT EXISTS business_testimonials (
 id UUID PRIMARY KEY, created_at TIMESTAMPTZ NOT NULL, updated_at TIMESTAMPTZ NOT NULL,
 business_id UUID NOT NULL, owner_id UUID NOT NULL, sort_order INT NOT NULL,
 author VARCHAR(150) NOT NULL, role VARCHAR(150), quote TEXT NOT NULL, rating INT);
ALTER TABLE contact_inquiries ADD COLUMN IF NOT EXISTS source VARCHAR(30) DEFAULT 'PORTFOLIO';
