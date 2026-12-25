-- Passages of transcripts with their embeddings, for search by meaning. Vectors of different models are not
-- comparable, so the model is part of the key. The server compares the vectors itself (exact search per account).
CREATE TABLE transcript_chunks (
    video_id   uuid NOT NULL REFERENCES videos (id) ON DELETE CASCADE,
    model      text NOT NULL,
    position   int  NOT NULL,
    input_hash text NOT NULL,
    text       text NOT NULL,
    embedding  real[] NOT NULL,
    PRIMARY KEY (video_id, model, position)
);
