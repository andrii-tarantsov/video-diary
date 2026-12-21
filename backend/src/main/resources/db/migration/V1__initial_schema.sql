-- Accounts are separate from sign-in identities (design document, section 12).
CREATE TABLE accounts (
    id                    uuid PRIMARY KEY,
    region                text        NOT NULL,
    status                text        NOT NULL DEFAULT 'active'
        CHECK (status IN ('active', 'blocked', 'deletion_pending')),
    -- Nothing is sent to an AI provider until the user turns this on (D-002).
    ai_processing_enabled boolean     NOT NULL DEFAULT false,
    ai_consent_at         timestamptz,
    location_precision    text        NOT NULL DEFAULT 'coarse'
        CHECK (location_precision IN ('coarse', 'exact')),
    language_hint         text,
    created_at            timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE identities (
    provider   text NOT NULL,
    subject    text NOT NULL,
    account_id uuid NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    email      text,
    PRIMARY KEY (provider, subject)
);
CREATE INDEX identities_account_idx ON identities (account_id);

CREATE TABLE videos (
    id                 uuid PRIMARY KEY,
    account_id         uuid        NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    status             text        NOT NULL DEFAULT 'created'
        CHECK (status IN ('created', 'uploading', 'uploaded', 'processing', 'ready', 'failed', 'upload_expired')),
    version            integer     NOT NULL DEFAULT 1,
    recorded_at        timestamptz NOT NULL,
    duration_ms        bigint      NOT NULL CHECK (duration_ms > 0),
    size_bytes         bigint      NOT NULL CHECK (size_bytes > 0),
    content_type       text        NOT NULL,
    -- SHA-256 of the creation request; distinguishes a repeated request from a conflicting one.
    request_hash       text        NOT NULL,
    crc32c             text,
    title              text,
    note               text,
    lat                double precision CHECK (lat BETWEEN -90 AND 90),
    lon                double precision CHECK (lon BETWEEN -180 AND 180),
    location_precision text CHECK (location_precision IN ('coarse', 'exact')),
    place_name         text,
    upload_started_at  timestamptz,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    deleted_at         timestamptz,
    CHECK ((lat IS NULL) = (lon IS NULL)),
    CHECK ((lat IS NULL) = (location_precision IS NULL))
);
CREATE INDEX videos_list_idx ON videos (account_id, recorded_at DESC, id DESC) WHERE deleted_at IS NULL;
CREATE INDEX videos_changes_idx ON videos (account_id, updated_at, id);

CREATE TABLE tags (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id uuid NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    name       text NOT NULL CHECK (name <> '')
);
-- Tag names are unique per account, ignoring case.
CREATE UNIQUE INDEX tags_name_idx ON tags (account_id, lower(name));

CREATE TABLE video_tags (
    video_id   uuid    NOT NULL REFERENCES videos (id) ON DELETE CASCADE,
    tag_id     uuid    NOT NULL REFERENCES tags (id) ON DELETE CASCADE,
    source     text    NOT NULL CHECK (source IN ('user', 'auto')),
    confidence real,
    position   integer NOT NULL DEFAULT 0,
    PRIMARY KEY (video_id, tag_id)
);
CREATE INDEX video_tags_tag_idx ON video_tags (tag_id);

CREATE TABLE transcripts (
    video_id   uuid PRIMARY KEY REFERENCES videos (id) ON DELETE CASCADE,
    language   text,
    text       text        NOT NULL,
    provider   text        NOT NULL,
    model      text        NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    -- 'simple' has no language-specific stemming, so it accepts recordings in any language.
    tsv        tsvector GENERATED ALWAYS AS (to_tsvector('simple', text)) STORED
);
CREATE INDEX transcripts_tsv_idx ON transcripts USING gin (tsv);

CREATE TABLE processing_jobs (
    video_id   uuid        NOT NULL REFERENCES videos (id) ON DELETE CASCADE,
    step       text        NOT NULL CHECK (step IN ('audio', 'thumb', 'stt', 'tags')),
    status     text        NOT NULL CHECK (status IN ('pending', 'running', 'done', 'failed', 'skipped')),
    attempts   integer     NOT NULL DEFAULT 0,
    error      text,
    updated_at timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (video_id, step)
);
