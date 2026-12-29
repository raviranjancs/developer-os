-- Phase 10 Business: organization link + enquiry pipeline.
-- Flyway disabled; ddl-auto adds columns. Apply manually after Neon backup. Idempotent.
ALTER TABLE business_portfolios ADD COLUMN IF NOT EXISTS organization_id UUID;
ALTER TABLE contact_inquiries ADD COLUMN IF NOT EXISTS business_id UUID;
-- Backfill legacy business enquiries to their owner's business.
UPDATE contact_inquiries c SET business_id = b.id
  FROM business_portfolios b
 WHERE c.business_id IS NULL AND c.source = 'BUSINESS' AND c.owner_id = b.owner_id;
CREATE UNIQUE INDEX IF NOT EXISTS uq_business_organization
  ON business_portfolios(organization_id) WHERE organization_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_contact_inquiries_business_status
  ON contact_inquiries(business_id, status, created_at DESC) WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_analytics_events_page_slug_type_created
  ON analytics_events(page_slug, event_type, created_at DESC);
DO $$ BEGIN
 IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname='fk_business_organization') THEN
  ALTER TABLE business_portfolios ADD CONSTRAINT fk_business_organization
   FOREIGN KEY(organization_id) REFERENCES organizations(id) ON DELETE SET NULL; END IF;
 IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname='fk_contact_inquiries_business') THEN
  ALTER TABLE contact_inquiries ADD CONSTRAINT fk_contact_inquiries_business
   FOREIGN KEY(business_id) REFERENCES business_portfolios(id) ON DELETE SET NULL; END IF;
END $$;
