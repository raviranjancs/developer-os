-- Shilp Phase 3: skill / skill-category uniqueness becomes per-owner.
--
-- Skills and categories were globally unique by name (and slug), which
-- made multi-user content impossible: the second user to add a skill
-- named "Java" or a category named "Languages" would hit a constraint
-- violation. The entities no longer declare unique=true; this migration
-- drops the old single-column unique constraints (whatever Hibernate
-- named them) and replaces them with per-owner unique indexes, keeping
-- uniqueness among legacy NULL-owner rows via partial indexes.
--
-- Flyway is still DISABLED (see V9 header for the preconditions). Apply
-- manually once against an existing database, or let Flyway run it on a
-- fresh database. Until it is applied to an existing database, the old
-- global constraints remain and same-named skills across users will be
-- rejected by the database. Idempotent: safe to run more than once.

DO $$
DECLARE
    target RECORD;
    con RECORD;
BEGIN
    FOR target IN
        SELECT * FROM (VALUES
            ('skills', 'name'),
            ('skill_categories', 'name'),
            ('skill_categories', 'slug')
        ) AS t(table_name, column_name)
    LOOP
        FOR con IN
            SELECT c.conname
            FROM pg_constraint c
            JOIN pg_class rel ON rel.oid = c.conrelid
            JOIN pg_attribute att ON att.attrelid = rel.oid
                AND att.attnum = ANY (c.conkey)
            WHERE c.contype = 'u'
              AND rel.relname = target.table_name
              AND att.attname = target.column_name
              AND array_length(c.conkey, 1) = 1
        LOOP
            EXECUTE format('ALTER TABLE %I DROP CONSTRAINT %I',
                           target.table_name, con.conname);
        END LOOP;
    END LOOP;
END $$;

-- One skill name per owner (case-insensitive); legacy rows unique among themselves.
CREATE UNIQUE INDEX IF NOT EXISTS ux_skills_owner_name
    ON skills (owner_id, lower(name)) WHERE owner_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_skills_legacy_name
    ON skills (lower(name)) WHERE owner_id IS NULL;

-- One category name / slug per owner; legacy rows unique among themselves.
CREATE UNIQUE INDEX IF NOT EXISTS ux_skill_categories_owner_name
    ON skill_categories (owner_id, lower(name)) WHERE owner_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_skill_categories_legacy_name
    ON skill_categories (lower(name)) WHERE owner_id IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_skill_categories_owner_slug
    ON skill_categories (owner_id, slug) WHERE owner_id IS NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS ux_skill_categories_legacy_slug
    ON skill_categories (slug) WHERE owner_id IS NULL;
