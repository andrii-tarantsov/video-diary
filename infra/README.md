# Deployment to Google Cloud

## Server versions
A push to `main` deploys the server: the job `deploy-server` in `.github/workflows/build-apk.yml` builds the image,
tags it with the commit and switches both Cloud Run services to it, after the server tests passed. It signs in without
a stored key (Workload Identity Federation, `ci.tf`); only the `main` branch of this repository is admitted.
The repository variables `GCP_PROJECT`, `GCP_WORKLOAD_PROVIDER` and `GCP_DEPLOY_ACCOUNT` hold the identifiers.

A server change that must be tried on a phone before the merge is deployed by hand (steps 4 and 5 below, with
`gcloud run deploy SERVICE --image IMAGE` in place of step 5): committed and tested code, one branch at a time.
The next push to `main` replaces it.

## Infrastructure
Terraform does not change the image of an existing service (`ignore_changes`). The state is in the bucket
`design-deploy-2026-12-tfstate`, with object versioning and a lock while a change runs. It contains the database
password. The bucket was created by hand:

    gcloud storage buckets create gs://BUCKET --project PROJECT --location us-central1 \
      --uniform-bucket-level-access --public-access-prevention
    gcloud storage buckets update gs://BUCKET --versioning

## First setup
Run on 2026-12-22 for the project `design-deploy-2026-12`.

1. The project owner signs in: `gcloud auth login` and `gcloud auth application-default login`.
2. Create the APIs, the image repository and the secret first:

       terraform -chdir=infra init
       terraform -chdir=infra apply -var project=PROJECT -var image=none \
         -target=google_artifact_registry_repository.server -target=google_secret_manager_secret.openai

3. The project owner stores the OpenAI key (the command reads it from the keyboard, press Ctrl-D twice at the end):

       gcloud secrets versions add openai-api-key --project PROJECT --data-file=-

4. Build the image in Cloud Build (enable `cloudbuild.googleapis.com` once):

       gcloud builds submit --project PROJECT --config infra/cloudbuild.yaml \
         --substitutions _IMAGE=us-central1-docker.pkg.dev/PROJECT/server/video-diary-server:TAG .
5. Create everything else: `terraform -chdir=infra apply -var project=PROJECT -var image=IMAGE`. After the key of
   step 3 exists, add `-var openai_key_added=true`; without it the worker creates no transcripts.
6. Enable Identity Platform in the console, add Firebase to the project, enable the Google provider and register the
   Android app `dev.videodiary` with the SHA-1 fingerprint of the permanent signing key (the CI build prints it).
7. Set the repository variables for the app build: `SERVER_URL`, `FIREBASE_PROJECT_ID`, `FIREBASE_APP_ID`, `FIREBASE_API_KEY` and
   `GOOGLE_WEB_CLIENT_ID`. These are identifiers, not secrets.

Alerts (`monitoring.tf`) go to `alert_email`, set in `terraform.tfvars` (ignored by git): OpenAI errors, 5xx answers and
an unreachable API. The OpenAI account needs a positive credit balance; transcription fails without it.

