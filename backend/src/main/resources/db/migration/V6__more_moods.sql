-- The user can choose more moods than the model suggests (decision D-043). mood_model keeps its five values.
ALTER TABLE videos DROP CONSTRAINT videos_mood_user_check;
ALTER TABLE videos ADD CONSTRAINT videos_mood_user_check CHECK (mood_user IN (
    'very_good', 'good', 'neutral', 'bad', 'very_bad',
    'excited', 'loved', 'grateful', 'proud', 'calm', 'amused', 'thoughtful', 'surprised', 'tired', 'anxious',
    'angry', 'sick'
));
