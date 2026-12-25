-- Plans and the features they give (design document, section 12). Subscriptions are added together with purchases.
CREATE TABLE features (
    key         text PRIMARY KEY,
    description text NOT NULL
);

CREATE TABLE plans (
    code       text PRIMARY KEY,
    name       text    NOT NULL,
    rank       integer NOT NULL,
    is_default boolean NOT NULL DEFAULT false
);
CREATE UNIQUE INDEX plans_one_default ON plans (is_default) WHERE is_default;

-- A published version is never edited; a change creates a new version.
CREATE TABLE plan_versions (
    id           integer PRIMARY KEY GENERATED ALWAYS AS IDENTITY,
    plan_code    text    NOT NULL REFERENCES plans (code),
    version      integer NOT NULL,
    status       text    NOT NULL CHECK (status IN ('draft', 'published', 'retired')),
    published_at timestamptz,
    UNIQUE (plan_code, version)
);

-- A switch is on with a value above 0; a limit stores its amount.
CREATE TABLE plan_features (
    plan_version_id integer NOT NULL REFERENCES plan_versions (id),
    feature_key     text    NOT NULL REFERENCES features (key),
    value           bigint  NOT NULL,
    PRIMARY KEY (plan_version_id, feature_key)
);

-- Replaces the value of the plan for one account.
CREATE TABLE entitlement_overrides (
    account_id  uuid   NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    feature_key text   NOT NULL REFERENCES features (key),
    value       bigint NOT NULL,
    until       timestamptz,
    granted_by  text   NOT NULL,
    reason      text,
    PRIMARY KEY (account_id, feature_key)
);

INSERT INTO features (key, description) VALUES
    ('cloud_sync', 'Videos and tags are stored on the server and shown on other devices'),
    ('ai_processing', 'Transcripts, automatic tags and mood');

-- The contents of the paid plans are not decided yet, so the free plan gives everything.
INSERT INTO plans (code, name, rank, is_default) VALUES ('free', 'Free', 0, true);
INSERT INTO plan_versions (plan_code, version, status, published_at) VALUES ('free', 1, 'published', now());
INSERT INTO plan_features (plan_version_id, feature_key, value)
    SELECT v.id, f.key, 1 FROM plan_versions v CROSS JOIN features f WHERE v.plan_code = 'free';
