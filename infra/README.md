# Deployment to Google Cloud

Not run yet: it needs a project with billing and `gcloud auth login`.

1. The project owner signs in: `gcloud auth login` and `gcloud auth application-default login`.
2. Create the APIs, the image repository and the secret first:

       terraform -chdir=infra init
       terraform -chdir=infra apply -var project=PROJECT -var image=none \
         -target=google_artifact_registry_repository.server -target=google_secret_manager_secret.openai

3. The project owner stores the OpenAI key (the command reads it from the keyboard, press Ctrl-D twice at the end):

       gcloud secrets versions add openai-api-key --project PROJECT --data-file=-

4. Build and push the image for linux/amd64, the platform of Cloud Run:
   `us-central1-docker.pkg.dev/PROJECT/server/video-diary-server:TAG`.
5. Create everything else: `terraform -chdir=infra apply -var project=PROJECT -var image=IMAGE`. After the key of
   step 3 exists, add `-var openai_key_added=true`; without it the worker creates no transcripts.
6. Enable Identity Platform with the Google provider in the console and register the Android app `dev.videodiary`
   with the SHA-1 fingerprint of the permanent signing key.
7. Build the app with `SERVER_URL`, `FIREBASE_PROJECT_ID`, `FIREBASE_APP_ID`, `FIREBASE_API_KEY` and
   `GOOGLE_WEB_CLIENT_ID`. These are identifiers, not secrets.

The Terraform state contains the generated database password. It is ignored by git; a remote state bucket has to be
set up before a second person or CI deploys.
