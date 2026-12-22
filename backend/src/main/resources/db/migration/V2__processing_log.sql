-- Input and output of the AI steps, kept while their quality is being judged (decision D-026).
CREATE TABLE processing_log (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    video_id    uuid        NOT NULL REFERENCES videos (id) ON DELETE CASCADE,
    step        text        NOT NULL,
    model       text,
    duration_ms bigint      NOT NULL,
    input       text,
    output      text,
    error       text,
    created_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX processing_log_video_idx ON processing_log (video_id, id);
