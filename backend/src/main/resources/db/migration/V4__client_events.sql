-- Technical events of the app (network, upload progress, errors), kept for 30 days (decision D-029).
CREATE TABLE client_events (
    id          bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id  uuid        NOT NULL REFERENCES accounts (id) ON DELETE CASCADE,
    device      text        NOT NULL,
    app_build   int         NOT NULL,
    at          timestamptz NOT NULL,
    received_at timestamptz NOT NULL DEFAULT now(),
    name        text        NOT NULL,
    video_id    uuid,
    detail      text        NOT NULL
);
CREATE INDEX client_events_account_idx ON client_events (account_id, at);
