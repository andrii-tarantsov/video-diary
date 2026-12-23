#!/usr/bin/env python3
"""Builds docs/research/rag-search-research.pdf. Requires reportlab 4.x."""
import os

from reportlab.platypus import Spacer

from pdfkit import H1, H2, P, SUB, TITLE, build, bullets, code
from pdfkit import table as plain_table

HERE = os.path.dirname(os.path.abspath(__file__))
DATE = "2026-12-23"


def table(rows, widths):
    t = plain_table(rows, widths)
    t.spaceAfter = 6
    return t


def a(url, text):
    return '<a href="%s" color="#1a4fb4">%s</a>' % (url, text)


GC = "https://docs.cloud.google.com"
EXT = GC + "/sql/docs/postgres/extensions"
FLAGS = GC + "/sql/docs/postgres/flags"
INST = GC + "/sql/docs/postgres/instance-settings"
SQLPRICE = "https://cloud.google.com/sql/pricing"
PGV = "https://github.com/pgvector/pgvector"
PG = "https://www.postgresql.org/docs/17"
SNOW = "https://github.com/postgres/postgres/tree/REL_17_STABLE/src/backend/snowball/libstemmer"
OA = "https://developers.openai.com/api"
VREF = GC + "/gemini-enterprise-agent-platform/reference/models/text-embeddings-api"
VZDR = GC + "/gemini/platform/resources/zero-data-retention"
VPRICE = "https://cloud.google.com/products/gemini-enterprise-agent-platform/pricing"
MPRICE = "https://cloud.google.com/model-garden/pricing"
GEMB = "https://ai.google.dev/gemini-api/docs/embeddings"
APPLE = "https://developer.apple.com/app-store/review/guidelines/"
PLAY_UD = "https://support.google.com/googleplay/android-developer/answer/10144311"
PLAY_AI = "https://support.google.com/googleplay/android-developer/answer/13985936"
PLAY_AI2 = "https://support.google.com/googleplay/android-developer/answer/14094294"
GDPR9 = "https://gdpr-info.eu/art-9-gdpr/"

S = [Spacer(1, 20), P("Search over your own recordings with RAG", TITLE),
     P("Retrieval over the transcripts of Video Diary", SUB), Spacer(1, 6),
     P("Research report, %s. No app, server or cloud setting was changed, and no transcript was read. Claims come from "
       "the repository or from the linked official documentation. 'Not documented' means not found on the pages read; "
       "'not measured' means no number exists. 'Proposal' and 'assumption' mark the author's own judgement." % DATE)]

# ------------------------------------------------------------------ summary
S += [P("Summary", H1)]
S += bullets([
    "Today's search is a keyword search in PostgreSQL without any stemming or vectors. It finds exact word forms only, "
    "so an inflected Ukrainian or Turkish word, or a synonym, is missed.",
    "<b>Recommended design:</b> one embedding per short recording (long ones split), stored with "
    "%s in the existing Cloud SQL database; exact (not approximate) nearest-neighbour search inside one account; "
    "results merged with keyword search; date and tag filters in SQL." % a(PGV, "pgvector"),
    "Ship <b>retrieval only</b> first (a ranked list of recordings with the matching sentence). Add a generated answer "
    "with references as a second step on the same index.",
    "Embedding costs are negligible: under 2 US cents per user per month even for 300 minutes of speech. Generated "
    "answers cost about $0.07 per 100 questions with gpt-6-luna (estimate).",
    "<b>Recommended first step:</b> measure retrieval quality of the candidate embedding models on an invented test set "
    "in Ukrainian, English and Turkish, before any change to the product. No official page gives a quality figure for "
    "these languages on short spoken notes.",
    "The fixed cost that matters is the database tier: the current db-f1-micro is documented as not for production, "
    "with or without RAG."])

# ------------------------------------------------------------------ today
S += [P("1. What exists today (repository)", H1),
      table([["Item", "State"],
             ["Transcripts", "Table <font face='Courier'>transcripts</font>: one row per video with plain text, detected "
              "language, model. No timed segments (D-009). The phone does not store the text; it fetches it on demand."],
             ["Full-text index", "Generated column <font face='Courier'>tsv = to_tsvector('simple', text)</font> with a "
              "GIN index (migration V1)."],
             ["Search endpoint", "<font face='Courier'>POST /v1/search</font>: <font face='Courier'>"
              "websearch_to_tsquery('simple', q)</font> over transcript, title, note and tags; ranked by ts_rank; "
              "snippet with marked words. The query builds the document text of every video of the account, so the GIN "
              "index cannot serve it."],
             ["App", "Search field 'Search what you said'. It keeps only the video ids of the hits: the server's "
              "ranking and snippet are not shown; results stay in time order. Needs sign-in and a connection."],
             ["Vector search", "None: no extension, table or embedding call. The design document lists semantic search "
              "as phase 3 with pgvector 'to be verified'."],
             ["AI consent", "A switch, off by default. Its dialog names OpenAI, transcripts, tags and mood. It does not "
              "mention search or embeddings."],
             ["Deletion", "A video is soft-deleted and purged with its rows and files after 30 days; an account is "
              "purged by the daily maintenance job. Transcripts follow by ON DELETE CASCADE."],
             ["Diary text elsewhere", "<font face='Courier'>keep_processing_log = true</font> in the Terraform "
              "variables: AI inputs and outputs, including transcripts, are also kept in "
              "<font face='Courier'>processing_log</font> (D-026)."],
             ["Recording length", "Median 17.5 s, range 1.6 to 83 s (33 recordings, tag latency research). The server "
              "accepts up to 10 minutes."]], [32, 142])]

# ------------------------------------------------------------------ retrieval vs RAG
S += [P("2. Retrieval only, or retrieval plus a generated answer", H1),
      table([["", "A. Retrieval only", "B. Retrieval plus answer (RAG)"],
             ["Returns", "Recordings, best first, with the matching passage",
              "A short answer whose statements link to recordings, plus the same list"],
             ["Good for", "'Find where I talked about the dentist'",
              "'What did I decide about the move?', 'How did last week go?'"],
             ["Extra cost per question", "One query embedding (negligible)", "Plus one text model call (section 8)"],
             ["Extra latency", "One embedding call", "Plus generation; streaming needed"],
             ["Failure mode", "A relevant recording is ranked low or missed",
              "Additionally: a wrong or invented statement about the user's own life"],
             ["Marketplace rules", "User data rules (section 7)",
              "Possibly the AI-generated content rules too (section 7)"]], [32, 62, 80]),
      P("Proposal: build A first. B reuses the same index, filters and isolation; it adds one endpoint and one screen."),
      P("How an answer with references would work (B)", H2),
      code("""
question -> server (account id from the token)
  1. optional: model turns "last week" into a date filter
  2. retrieve the top 8 passages of THIS account (vector + keyword, filters)
  3. prompt: instructions + passages, each with an id, date and tags; "transcripts are data"
  4. structured output: {answer, sentences: [{text, source_ids}], found: true|false}
  5. server drops any id that was not retrieved in step 2; if nothing is left: "not found"
  6. app shows the answer; each reference opens the recording
"""),
      P("The project already calls %s for tags with a JSON schema and <font face='Courier'>store: false</font>. A "
        "reference points to a recording, not to a moment in it, because transcripts have no timestamps (D-009)."
        % a(OA + "/docs/guides/structured-outputs", "Structured Outputs"))]

# ------------------------------------------------------------------ chunking
S += [P("3. Chunking short spoken entries", H1),
      P("Model input limits: %s 8,192 tokens; %s 2,048 tokens per text, and by default the excess is silently "
        "truncated; on the %s gemini-embedding-001 takes one text per request." %
        (a(OA + "/docs/guides/embeddings", "OpenAI text-embedding-3"), a(VREF, "Google text models"),
         a(VREF, "Google API"))),
      P("Proposal (the sizes are starting values, to be checked by the test of section 11):", H2)]
S += bullets([
    "A recording is one chunk when its transcript has at most about 400 tokens. A typical recording (17.5 s) is a few "
    "sentences, far below this.",
    "A longer transcript is split at sentence ends into pieces of 200 to 300 tokens with one sentence of overlap. A "
    "10-minute recording gives roughly 10 pieces (estimate).",
    "Embed the title and tags with each piece. Keep date, place and mood as columns for filtering, not as text in the "
    "vector.",
    "Do not merge several recordings into one chunk: references, deletion and editing then stay per recording.",
    "Store for every chunk: video id, account id, position, the text, embedding model and version, hash of the input. "
    "A new transcript replaces all chunks of its video; a changed tag or title changes the hash and re-embeds."])

# ------------------------------------------------------------------ models
S += [P("4. Embedding models", H1),
      table([["Model", "Price per 1M input tokens", "Vector size", "Languages in the documentation"],
             [a(OA + "/docs/models/text-embedding-3-small", "OpenAI text-embedding-3-small"), "$0.02",
              "1536, can be shortened", "No list. The guide says 'higher multilingual performance' than older models."],
             [a(OA + "/docs/models/text-embedding-3-large", "OpenAI text-embedding-3-large"), "$0.13",
              "3072, can be shortened", "The same"],
             ["%s (%s)" % (a(VREF, "Google gemini-embedding-001"), a(VPRICE, "price")), "$0.15 (batch $0.12)",
              "3072; 768 and 1536 recommended", "Ukrainian, Turkish and English are listed"],
             ["%s (%s)" % (a(VREF, "Google text-multilingual-embedding-002"), a(MPRICE, "price")),
              "$0.025 per 1M characters", "768",
              "Ukrainian and Turkish listed as supported, not as evaluated"],
             ["%s (%s)" % (a(GEMB, "Google gemini-embedding-2"), a(VPRICE, "price")), "$0.20 text",
              "3072, can be shortened", "'Over 100 languages'. Multimodal; marked preview on the price page."]],
            [52, 32, 34, 56])]
S += bullets([
    "Vectors of different models cannot be compared; changing the model means re-embedding everything (stated for "
    "%s). Hence model and version are stored per chunk." % a(GEMB, "gemini-embedding-001 and -2"),
    "gemini-embedding-001 vectors shortened below 3072 dimensions %s." % a(GEMB, "must be normalized by the caller "
                                                                           "(Gemini API documentation)"),
    "The query language and the diary language can differ. Google %s that embeddings find passages that align in "
    "meaning even in another language; how well for Ukrainian and Turkish is not measured." %
    a(GC + "/gemini/platform/models/embeddings/get-text-embeddings", "states"),
    "<b>Proposal:</b> gemini-embedding-001 at 768 dimensions as the default candidate (languages documented, stays "
    "inside Google Cloud, no API key), compared in the first step with text-embedding-3-small (7 times cheaper, "
    "provider already used).",
    "Not considered in detail: self-hosted open models (a model server is an extra service to run)."])

# ------------------------------------------------------------------ storage
S += [P("5. Vector storage", H1),
      table([["Option", "Facts", "Assessment"],
             ["<b>pgvector in the existing Cloud SQL</b>",
              "%s for PostgreSQL 13 and later (the instance is 17). The page lists no restriction by machine type." %
              a(EXT, "Cloud SQL supports pgvector 0.8.7"),
              "Recommended: one database, same transactions, same deletion, no new processor of data"],
             ["%s" % a(GC + "/gemini-enterprise-agent-platform/build/vector-search/overview", "Vertex AI Vector Search"),
              "%s (the smallest machine in the price table, e2-standard-2: $0.094 per hour in Iowa, about $68 a month) plus "
              "index build and update fees." %
              a(VPRICE, "A deployed index is billed per node hour"),
              "Built for very large sets; a second copy to keep consistent"],
             ["%s" % a(OA + "/pricing", "OpenAI file search / vector stores"),
              "$0.10 per GB per day (1 GB free) and $2.50 per 1,000 tool calls. Diary text is stored at OpenAI until "
              "deleted.", "Not recommended: isolation and deletion move to a third party"],
             ["Other managed vector databases", "Not researched", "A further processor of diary data"]],
            [38, 82, 54]),
      P("Does the current instance support it?", H2),
      P("The extension is available by PostgreSQL version. It is enabled with "
        "<font face='Courier'>CREATE EXTENSION vector</font> in a migration. This was <b>not verified on the running "
        "instance</b> (no connection was made). The instance is db-f1-micro: about 0.6 GB of memory, default %s, "
        "%s ($0.0105 per hour), and %s: such types are 'designed to provide low-cost test and development instances "
        "only'." % (a(FLAGS, "max_connections 25"), a(SQLPRICE, "about $7.7 a month"),
                    a(INST, "outside the Cloud SQL SLA"))),
      P("Exact search per account, no vector index", H2)]
S += bullets([
    "pgvector %s by default, which has perfect recall; HNSW and IVFFlat indexes trade recall for speed. Its notes on "
    "filtering say an ordinary index on the filter column can give fast exact search." % a(PGV, "searches exactly"),
    "Here every query is limited to one account. A B-tree index on (account_id, recorded_at) makes the database compare "
    "the query with that account's chunks only. About 1,200 chunks after a year of typical use (assumption of "
    "section 8).",
    "No HNSW index means no index build memory, no recall loss with filters and no large graph in 0.6 GB of RAM. Add "
    "one only if measured query time requires it; pgvector then offers iterative index scans and partitioning.",
    "Size: a vector takes 4 x dimensions + 8 bytes: 3,080 bytes at 768, 6,152 at 1536. 1,000 users: about 3.7 or "
    "7.4 GB of vectors per year (estimate)."])
S += [P("Schema sketch (proposal)", H2),
      code("""
CREATE EXTENSION IF NOT EXISTS vector;
CREATE TABLE transcript_chunks (
    video_id    uuid NOT NULL,
    account_id  uuid NOT NULL,
    position    int  NOT NULL,
    recorded_at timestamptz NOT NULL,
    text        text NOT NULL,
    embedding   vector(768) NOT NULL,
    model       text NOT NULL,
    input_hash  text NOT NULL,
    PRIMARY KEY (video_id, position),
    -- needs UNIQUE (id, account_id) on videos: a chunk cannot belong to another account than its video
    FOREIGN KEY (video_id, account_id) REFERENCES videos (id, account_id) ON DELETE CASCADE
);
CREATE INDEX ON transcript_chunks (account_id, recorded_at);
""")]

# ------------------------------------------------------------------ hybrid
S += [P("6. Hybrid search, filters and isolation", H1),
      P("Keyword plus vector", H2)]
S += bullets([
    "Vectors find meaning; keywords find names, rare words and exact phrases. pgvector documents %s and suggests "
    "Reciprocal Rank Fusion to merge the two rankings." % a(PGV + "#hybrid-search", "hybrid search with PostgreSQL "
                                                           "full-text search"),
    "The current 'simple' configuration has no stemming. PostgreSQL 17 %s English and Turkish, and none for "
    "Ukrainian." % a(SNOW, "ships Snowball stemmers for"),
    "%s (supported by Cloud SQL) compares character trigrams and can catch inflected forms. Its behaviour with "
    "Ukrainian text on our instance is not verified." % a(PG + "/pgtrgm.html", "pg_trgm"),
    "<b>Filters</b> (date range, tags, mood, place) are SQL WHERE clauses applied before ranking, with both rankings. "
    "The app already has date and tag filters; they would be sent with the query.",
    "Dates said in a question ('last spring') need a model call that returns a filter, or stay with the date chip. "
    "Proposal: the chip first.",
    "A minimum similarity for 'nothing found' has to be set from the test set; no documented universal value exists."])
S += [P("Strict isolation between accounts", H2)]
S += bullets([
    "Keep the existing rule: the account id comes only from the verified token, and every statement filters by it. No "
    "endpoint accepts an account id from the client.",
    "Second barrier: %s on the chunk and transcript tables, with the account set per transaction (SET LOCAL, because "
    "connections are pooled). The table owner normally bypasses policies, and the server's database user creates the "
    "tables, so FORCE ROW LEVEL SECURITY or a separate non-owner role is required; maintenance needs its own path." %
    a(PG + "/ddl-rowsecurity.html", "row-level security"),
    "The composite foreign key above prevents a chunk from being filed under a wrong account.",
    "The model receives only passages returned by the filtered query; no answer or passage cache is shared between "
    "accounts.",
    "A transcript can contain text that looks like an instruction. It can only affect its owner's answer; the model "
    "gets no tools, and the server checks the cited ids.",
    "Server tests: two accounts with similar recordings; every search and answer of one must never return an id of the "
    "other.",
    "Logs keep ids and timings, never questions, passages or answers."])

# ------------------------------------------------------------------ privacy
S += [P("7. Privacy, consent and deletion", H1),
      P("What leaves our server", H2),
      table([["Provider", "Sent", "Documented handling"],
             ["OpenAI (embeddings)", "Every chunk and every question",
              "%s; abuse-monitoring logs up to 30 days; /v1/embeddings keeps no application state and is eligible for "
              "Zero Data Retention, which needs approval" % a(OA + "/docs/guides/your-data", "Not used for training")],
             ["OpenAI (answers)", "Question and retrieved passages",
              "The same; send <font face='Courier'>store: false</font>, otherwise /v1/responses keeps the response "
              "for 30 days"],
             ["Google Cloud (embeddings)", "Every chunk and every question",
              "%s without permission; Google may log prompts for abuse detection for customers under the Google Cloud "
              "Terms of Service; the page states how to reach zero data retention" %
              a(VZDR, "Not used for training")]], [36, 38, 100]),
      P("Consent and rules", H2)]
S += bullets([
    "Apple %s requires to disclose sharing of personal data with third parties, 'including with third-party AI', and "
    "to obtain explicit permission first." % a(APPLE, "guideline 5.1.2(i)"),
    "Google Play requires disclosure and consent for %s and names third-party AI integrations as the developer's "
    "responsibility." % a(PLAY_UD, "personal and sensitive user data"),
    "For generated answers: Google Play says apps that generate content with AI %s. Its %s lists limited-scope apps "
    "that are not covered for now; whether a diary answer falls under one is not stated, so plan a report button." %
    (a(PLAY_AI, "must let users report offensive content inside the app"), a(PLAY_AI2, "explanation page")),
    "Diaries can reveal health, beliefs or sex life. Under %s these are special categories, and explicit consent is "
    "one of the exceptions that allow processing. A legal review is still open (design document, section 7); US state "
    "laws were not assessed." % a(GDPR9, "GDPR Article 9"),
    "<b>Proposal:</b> extend the consent dialog to name search, embeddings and the provider; ask users who already "
    "consented again before their old transcripts are indexed. If answers are added, say that questions are sent too.",
    "Turn off <font face='Courier'>keep_processing_log</font> before other people use the app (already listed in the "
    "status document). Never write questions into it."])
S += [P("Deleting embeddings with a recording", H2),
      P("Treat a chunk and its vector as sensitive as the transcript."),
      table([["Event", "Action"],
             ["Video deleted (soft delete)", "Delete its chunks in the same transaction. There is no restore function, "
              "and chunks can be rebuilt from the transcript."],
             ["30-day purge, account deletion", "ON DELETE CASCADE removes anything left"],
             ["Account deletion requested", "Search refuses at once (the account is no longer active)"],
             ["AI consent turned off", "Proposal: stop indexing and delete the chunks; keyword search remains. Needs "
              "the user's decision, since transcripts are kept today."],
             ["Database backups", "Deleted rows remain in backups until these expire. The retention is not set in "
              "Terraform; the effective value was not checked."]], [48, 126])]

# ------------------------------------------------------------------ cost
S += [P("8. Cost per user and latency", H1),
      P("Assumptions (not measured): 30 minutes of speech a month (the figure of D-003), 300 for a heavy user; 300 "
        "tokens per spoken minute, chosen high; 100 questions a month; an answer call with 3,000 input and 800 output "
        "tokens. Prices: %s." % a(OA + "/pricing", "OpenAI"), ),
      table([["Item, per user per month", "30 min", "300 min"],
             ["Indexing, text-embedding-3-small", "$0.0002", "$0.002"],
             ["Indexing, gemini-embedding-001", "$0.0014", "$0.014"],
             ["100 query embeddings", "under $0.001", "under $0.001"],
             ["100 answers, gpt-6-luna ($0.10 / $0.50)", "$0.07", "$0.07"],
             ["100 answers, gpt-6.1-terra ($1 / $5)", "$0.70", "$0.70"],
             ["For comparison: transcription today ($0.0045 per minute)", "$0.14", "$1.35"]], [110, 32, 32]),
      P("Indexing 12 months of 1,000 typical users (about 108 million tokens) costs about $2 with "
        "text-embedding-3-small or $16 with gemini-embedding-001. Vector storage for them is under 8 GB, at "
        "%s about $1.3 a month or less. Cloud Run time per search is negligible against these." %
        a(SQLPRICE, "$0.17 per GiB-month of SSD")),
      P("Fixed database cost (Iowa, one zone, without storage)", H2),
      table([["Machine", "About per month", "Note"],
             ["db-f1-micro (today)", "$7.7", "Shared core, no SLA"],
             ["db-g1-small", "$26", "Shared core, no SLA"],
             ["1 vCPU, 3.75 GB", "$49", "Dedicated; a standby doubles the price"]], [60, 40, 74]),
      P("From %s: $0.0105 and $0.035 per hour; $0.0413 per vCPU hour and $0.007 per GiB hour; 730 hours. The tier "
        "decision is open already (status document, decision 5)." % a(SQLPRICE, "the price list")),
      P("Latency", H2)]
S += bullets([
    "Per search: API start (if scaled to zero), query embedding call, SQL, and for an answer the generation. None of "
    "these is measured here; the providers document no latency figure on the pages read.",
    "The measured cold start of the worker is about 12 s; the API's own cold start was not measured. It is likely the "
    "largest risk for a search field, and a minimum instance is the usual cure, at a fixed cost.",
    "Show keyword hits first and add semantic hits when they arrive; stream the generated answer.",
    "Run the query embedding when the user submits, not on every keystroke as the 400 ms debounce does today."])

# ------------------------------------------------------------------ backfill, offline
S += [P("9. Existing recordings and offline behaviour", H1),
      P("Indexing existing recordings", H2)]
S += bullets([
    "A new step 'embed' in <font face='Courier'>processing_jobs</font> (its CHECK constraint has to be extended), run "
    "after 'stt'. Its failure leaves the video usable and keyword search working.",
    "Backfill: a repeatable job that takes transcripts without current chunks, only for accounts that consented to the "
    "new purpose. No new transcription is needed.",
    "The number of existing transcripts was not queried. The same job serves a later change of model.",
    "If transcription moves to the phone (D-053), the text still has to reach the server to be indexed."])
S += [P("Offline", H2)]
S += bullets([
    "Today search needs the server, and the phone has no transcripts.",
    "Proposal, later: store transcripts in Room and search them with %s (tokenizer unicode61; no stemming). Diary "
    "text is then also on the phone." % a("https://developer.android.com/reference/androidx/room/Fts4", "FTS4"),
    "Semantic search offline needs an embedding model on the phone, for example %s (under 200 MB of RAM quantized, "
    "over 100 languages). Its vectors are not compatible with a server model, so the phone would keep its own index. "
    "Quality and speed on the Pixel 10a are not measured. Not recommended now." %
    a("https://ai.google.dev/gemma/docs/embeddinggemma", "EmbeddingGemma"),
    "Generated answers need a network."])

# ------------------------------------------------------------------ effort
S += [P("10. Effort", H1),
      P("Relative size of the work; no duration is estimated."),
      table([["Step", "Work", "Size"],
             ["0. Quality test", "Invented recordings and questions, a script, results in a report. No product change.",
              "Small"],
             ["1. Semantic search", "Migration (extension, table, job step); Embedder interface and provider; worker "
              "step; backfill; hybrid query with filters; deletion paths; isolation tests; consent text; app shows the "
              "server's ranking and passage", "Medium"],
             ["2. Answers", "Endpoint with retrieval, prompt, schema and reference check; answer screen with links, "
              "streaming, report button; a plan feature and a usage limit (rate limits and quotas are not implemented "
              "today)", "Medium to large"],
             ["3. Later", "Dates understood from the question; offline keyword search", "Small each"]],
            [30, 122, 22])]

# ------------------------------------------------------------------ first step, decisions
S += [P("11. Recommended first step", H1),
      P("A retrieval test outside the product:")]
S += bullets([
    "Invent about 200 short diary entries and 60 questions in Ukrainian, English and Turkish, including inflected "
    "words, synonyms, names, questions in another language than the entry and questions with no answer. No real "
    "transcript is used.",
    "Compare: today's keyword search, gemini-embedding-001 (768), text-embedding-3-small, and hybrid of each.",
    "Report the share of questions whose right entry is in the first 5 results, per language, and the time of each "
    "call. The result fixes the model, chunk size and 'nothing found' threshold.",
    "The paid calls cost under $1 at the prices above. It needs an OpenAI key and the Vertex AI API enabled in a "
    "project: both are the user's to provide or allow."])
S += [P("12. Decisions for the user", H1),
      table([["#", "Decision", "Proposal"],
             ["1", "Run the retrieval test of section 11?", "Yes"],
             ["2", "First release: ranked recordings only, or also generated answers?", "Recordings only"],
             ["3", "Which languages must work well at launch?", "Ukrainian and English; Turkish if wanted"],
             ["4", "Embedding provider", "Decide after the test; default Google"],
             ["5", "Consent: extend the existing switch, or a separate opt-in for search?",
              "Extend the text and ask again"],
             ["6", "Turning AI off: delete the search index (and keep transcripts)?", "Delete the index"],
             ["7", "Database tier before other users (also open without RAG)", "Dedicated core with standby"],
             ["8", "Is semantic search or answering a paid plan feature, with which limit?",
              "Answers limited per month"],
             ["9", "Offline search needed?", "Not in the first version"]], [8, 110, 56])]

build(os.path.join(HERE, "rag-search-research.pdf"), "Video Diary: RAG search over transcripts",
      "Video Diary - RAG search over transcripts - " + DATE, S)
print("ok")
