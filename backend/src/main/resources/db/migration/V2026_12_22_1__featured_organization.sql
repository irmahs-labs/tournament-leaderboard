-- The home page's example is the organisation a platform admin chose, no longer the one that saved a
-- game last, which anyone could become. One at most. The version before this one keeps working during
-- a deploy: the new column has a default, and the index dropped only made its query faster.

ALTER TABLE organizations ADD COLUMN is_featured boolean NOT NULL DEFAULT false;

CREATE UNIQUE INDEX one_featured_organization ON organizations (is_featured) WHERE is_featured;

-- Only finding the one that saved a game last used it.
DROP INDEX organizations_last_activity;

-- The one on the home page today.
UPDATE organizations SET is_featured = true WHERE slug = 'alsace-arena';
