# GitHub Actions deploys the server: it pushes an image and switches the two services to it. Everything else is
# changed by Terraform by hand. https://github.com/google-github-actions/auth
locals {
  # Numeric id of andrii-tarantsov/video-diary. A name can be taken over by somebody else, an id is never reused.
  github_repository_id = "1504511948"
}

resource "google_project_service" "ci" {
  for_each           = toset(["iamcredentials.googleapis.com", "sts.googleapis.com"])
  service            = each.value
  disable_on_destroy = false
}

resource "google_iam_workload_identity_pool" "github" {
  workload_identity_pool_id = "github"
  depends_on                = [google_project_service.ci]
}

resource "google_iam_workload_identity_pool_provider" "github" {
  workload_identity_pool_id          = google_iam_workload_identity_pool.github.workload_identity_pool_id
  workload_identity_pool_provider_id = "video-diary"
  attribute_mapping = {
    "google.subject"          = "assertion.sub"
    "attribute.repository_id" = "assertion.repository_id"
    "attribute.ref"           = "assertion.ref"
  }
  # The repository is public: only runs for its main branch get a token. Pull requests run on other refs.
  attribute_condition = "assertion.repository_id == '${local.github_repository_id}' && assertion.ref == 'refs/heads/main'"
  oidc {
    issuer_uri = "https://token.actions.githubusercontent.com"
  }
}

resource "google_service_account" "deploy" {
  account_id   = "video-diary-deploy"
  display_name = "Deploys the server from GitHub Actions"
}

resource "google_service_account_iam_member" "github" {
  service_account_id = google_service_account.deploy.name
  role               = "roles/iam.workloadIdentityUser"
  member             = "principalSet://iam.googleapis.com/${google_iam_workload_identity_pool.github.name}/attribute.repository_id/${local.github_repository_id}"
}

resource "google_artifact_registry_repository_iam_member" "deploy" {
  repository = google_artifact_registry_repository.server.name
  location   = var.region
  role       = "roles/artifactregistry.writer"
  member     = google_service_account.deploy.member
}

resource "google_cloud_run_v2_service_iam_member" "deploy" {
  for_each = { api = google_cloud_run_v2_service.api.name, worker = google_cloud_run_v2_service.worker.name }
  name     = each.value
  location = var.region
  role     = "roles/run.developer"
  member   = google_service_account.deploy.member
}

# A new revision runs as the account of the service.
resource "google_service_account_iam_member" "deploy_as" {
  for_each           = local.servers
  service_account_id = each.value.name
  role               = "roles/iam.serviceAccountUser"
  member             = google_service_account.deploy.member
}

output "github_provider" { value = google_iam_workload_identity_pool_provider.github.name }
output "deploy_account" { value = google_service_account.deploy.email }
