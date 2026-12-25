-- The mood found by the model and the mood chosen by the user are separate: the user's choice is shown,
-- the model's answer is kept (decision D-027).
ALTER TABLE videos
    ADD COLUMN mood_model text CHECK (mood_model IN ('very_good', 'good', 'neutral', 'bad', 'very_bad')),
    ADD COLUMN mood_user  text CHECK (mood_user IN ('very_good', 'good', 'neutral', 'bad', 'very_bad'));

-- Every change by the user; an empty mood means the return to the automatic one.
CREATE TABLE mood_edits (
    id         bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    video_id   uuid        NOT NULL REFERENCES videos (id) ON DELETE CASCADE,
    mood       text,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX mood_edits_video_idx ON mood_edits (video_id, id);
