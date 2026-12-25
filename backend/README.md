# Video Diary server

Admin page (`/admin`): the processing results of the signed-in account, for addresses listed in `ADMIN_EMAILS`.
`KEEP_PROCESSING_LOG=true` on the worker records the input and output of the AI steps. Local use: run `runDev` with
`DEV_BASE_URL=http://localhost:8080` and enter `user-admin`.

Kotlin and Ktor. One image, two services: the API and the worker (`ROLE=worker`), which runs ffmpeg and calls OpenAI.

## Tests
PostgreSQL and ffmpeg are required. Start the test database once (`colima start` first after a reboot):

    docker run -d --name video-diary-test-db -e POSTGRES_USER=test -e POSTGRES_PASSWORD=test \
      -e POSTGRES_DB=videodiary_test -p 127.0.0.1:55432:5432 postgres:17-alpine

    ./gradlew -p backend test

## Local server without Google Cloud
`./gradlew -p backend runDev` starts the API on port 8080 with a folder instead of Cloud Storage and test tokens
(`user-<name>`). OpenAI is called only if `OPENAI_API_KEY` is set. To test the app against it on the emulator:

    SERVER_URL=http://10.0.2.2:8080 DEV_TOKEN=user-emulator ~/projects/android-toolkit/bin/test-on-emulator.sh

## Environment variables
| Variable | Service | Meaning |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD`, `CLOUD_SQL_INSTANCE` | both | Database |
| `REGION`, `BUCKET` | both | Region and video bucket |
| `GOOGLE_CLOUD_PROJECT`, `TASK_QUEUE`, `TASK_SERVICE_ACCOUNT`, `WORKER_URL` | API | Tokens and task queue |
| `OPENAI_API_KEY` | worker | Transcription and tags |

Terraform sets all of them, see `infra/README.md`.
