-- The home page's example is the organisation a platform admin chose, no longer the one that saved a
-- game last, which anyone could become. One at most. Only adds a column with a default, so the
-- version before this one keeps working during a deploy.

ALTER TABLE organizations ADD COLUMN is_featured boolean NOT NULL DEFAULT false;

CREATE UNIQUE INDEX one_featured_organization ON organizations (is_featured) WHERE is_featured;

-- The one on the home page today.
UPDATE organizations SET is_featured = true WHERE slug = 'alsace-arena';
