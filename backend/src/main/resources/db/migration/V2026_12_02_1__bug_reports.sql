-- Bug reports sent from the app's footer by someone signed in, for the platform admin. Not tied to
-- an organisation, so no row-level security: only the platform admin's screen reads them. Deleted
-- with the account that sent them. Only adds a table, so the version before this one keeps
-- working during a deploy.

CREATE TABLE bug_reports (
  id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  user_id     uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
  message     varchar(2000) NOT NULL,
  page        varchar(300),               -- the address it was sent from, such as /alsace-arena/results
  version     varchar(50),                -- the app's version then
  browser     varchar(300),               -- the browser's User-Agent
  created_at  timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX bug_reports_by_date ON bug_reports (created_at DESC);
CREATE INDEX bug_reports_by_user ON bug_reports (user_id);
