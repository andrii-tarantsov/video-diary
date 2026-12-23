terraform {
  required_version = ">= 1.9"
  # Shared by everyone who deploys; locked while a change runs. The bucket is created by hand (see README.md).
  backend "gcs" {
    bucket = "design-deploy-2026-12-tfstate"
    prefix = "video-diary"
  }
  required_providers {
    google = { source = "hashicorp/google" }
    random = { source = "hashicorp/random" }
  }
}

variable "project" { type = string }

variable "region" {
  type    = string
  default = "us-central1"
}

variable "image" {
  description = "Server image with its tag. Used when a service is created; later versions are deployed by GitHub Actions"
  type        = string
  default     = ""
}

variable "openai_key_added" {
  description = "Set to true after a version was added to the openai-api-key secret"
  type        = bool
  default     = false
}

variable "web_api_key" {
  description = "API key of the Firebase web app, used by the admin page. An identifier, not a secret."
  type        = string
  default     = ""
}

variable "admin_emails" {
  description = "Addresses that may open /admin, separated by commas. Empty: there is no admin page."
  type        = string
  default     = ""
}

variable "keep_processing_log" {
  description = "Keep the input and output of the AI steps, to judge their quality"
  type        = bool
  default     = false
}

locals {
  # Must equal MAX_ATTEMPTS in Main.kt.
  max_attempts = 5
  services = [
    "artifactregistry", "cloudscheduler", "cloudtasks", "iam", "iamcredentials", "identitytoolkit", "run", "secretmanager",
    "sqladmin", "storage",
    # Embeddings of Google models for search.
    "aiplatform",
  ]
}

provider "google" {
  project = var.project
  region  = var.region
}

resource "google_project_service" "api" {
  for_each           = toset(local.services)
  service            = "${each.value}.googleapis.com"
  disable_on_destroy = false
}

resource "google_artifact_registry_repository" "server" {
  repository_id = "server"
  location      = var.region
  format        = "DOCKER"
  depends_on    = [google_project_service.api]
}

# ---------------------------------------------------------------- storage

resource "google_storage_bucket" "videos" {
  name                        = "${var.project}-videos"
  location                    = var.region
  uniform_bucket_level_access = true
  public_access_prevention    = "enforced"
  depends_on                  = [google_project_service.api]
}

resource "google_sql_database_instance" "main" {
  name                = "video-diary"
  database_version    = "POSTGRES_17"
  region              = var.region
  deletion_protection = true
  settings {
    edition = "ENTERPRISE"
    # Smallest instance without a standby (D-006); not covered by an SLA.
    tier = "db-f1-micro"
    backup_configuration {
      enabled                        = true
      point_in_time_recovery_enabled = true
    }
    ip_configuration {
      # No authorized networks: only the Cloud SQL connector can connect.
      ipv4_enabled = true
      ssl_mode     = "ENCRYPTED_ONLY"
    }
  }
  depends_on = [google_project_service.api]
}

resource "google_sql_database" "main" {
  name     = "videodiary"
  instance = google_sql_database_instance.main.name
}

resource "random_password" "database" {
  length  = 32
  special = false
}

resource "google_sql_user" "server" {
  name     = "server"
  instance = google_sql_database_instance.main.name
  password = random_password.database.result
}

resource "google_secret_manager_secret" "database" {
  secret_id = "database-password"
  replication {
    auto {}
  }
  depends_on = [google_project_service.api]
}

resource "google_secret_manager_secret_version" "database" {
  secret      = google_secret_manager_secret.database.id
  secret_data = random_password.database.result
}

# The value is added by the project owner, never by Terraform (see README.md).
resource "google_secret_manager_secret" "openai" {
  secret_id = "openai-api-key"
  replication {
    auto {}
  }
  depends_on = [google_project_service.api]
}

# ---------------------------------------------------------------- identities

resource "google_service_account" "api" {
  account_id   = "video-diary-api"
  display_name = "Video Diary API"
}

resource "google_service_account" "worker" {
  account_id   = "video-diary-worker"
  display_name = "Video Diary worker"
}

resource "google_service_account" "tasks" {
  account_id   = "video-diary-tasks"
  display_name = "Calls the worker from Cloud Tasks"
}

locals {
  servers = {
    api    = google_service_account.api
    worker = google_service_account.worker
  }
}

resource "google_project_iam_member" "sql" {
  for_each = local.servers
  project  = var.project
  role     = "roles/cloudsql.client"
  member   = each.value.member
}

resource "google_secret_manager_secret_iam_member" "database" {
  for_each  = local.servers
  secret_id = google_secret_manager_secret.database.id
  role      = "roles/secretmanager.secretAccessor"
  member    = each.value.member
}

resource "google_secret_manager_secret_iam_member" "openai" {
  secret_id = google_secret_manager_secret.openai.id
  role      = "roles/secretmanager.secretAccessor"
  member    = google_service_account.worker.member
}

# The API transcribes and tags right after a recording and answers questions about the diary.
resource "google_secret_manager_secret_iam_member" "openai_api" {
  secret_id = google_secret_manager_secret.openai.id
  role      = "roles/secretmanager.secretAccessor"
  member    = google_service_account.api.member
}

resource "google_project_iam_member" "vertex" {
  project = var.project
  role    = "roles/aiplatform.user"
  member  = google_service_account.api.member
}

resource "google_storage_bucket_iam_member" "objects" {
  for_each = local.servers
  bucket   = google_storage_bucket.videos.name
  role     = "roles/storage.objectUser"
  member   = each.value.member
}

# Signed URLs are created without a key file: each service signs as itself.
resource "google_service_account_iam_member" "sign" {
  for_each           = local.servers
  service_account_id = each.value.name
  role               = "roles/iam.serviceAccountTokenCreator"
  member             = each.value.member
}

resource "google_cloud_tasks_queue_iam_member" "enqueue" {
  name     = google_cloud_tasks_queue.videos.name
  location = var.region
  role     = "roles/cloudtasks.enqueuer"
  member   = google_service_account.api.member
}

# Needed to create tasks that carry the identity of this account.
resource "google_service_account_iam_member" "tasks_user" {
  service_account_id = google_service_account.tasks.name
  role               = "roles/iam.serviceAccountUser"
  member             = google_service_account.api.member
}

# ---------------------------------------------------------------- services

resource "google_cloud_tasks_queue" "videos" {
  name     = "videos"
  location = var.region
  rate_limits {
    max_concurrent_dispatches = 4
  }
  retry_config {
    max_attempts = local.max_attempts
    min_backoff  = "30s"
    max_backoff  = "3600s"
  }
  depends_on = [google_project_service.api]
}

locals {
  server_env = {
    REGION             = var.region
    BUCKET             = google_storage_bucket.videos.name
    DB_URL             = "jdbc:postgresql:///${google_sql_database.main.name}"
    DB_USER            = google_sql_user.server.name
    CLOUD_SQL_INSTANCE = google_sql_database_instance.main.connection_name
  }
}

resource "google_cloud_run_v2_service" "worker" {
  name     = "video-diary-worker"
  location = var.region
  template {
    service_account                  = google_service_account.worker.email
    timeout                          = "1800s"
    max_instance_request_concurrency = 1
    scaling {
      max_instance_count = 4
    }
    containers {
      image = var.image
      resources {
        limits = { cpu = "2", memory = "2Gi" }
      }
      env {
        name  = "KEEP_PROCESSING_LOG"
        value = tostring(var.keep_processing_log)
      }
      dynamic "env" {
        for_each = merge(local.server_env, { ROLE = "worker" })
        content {
          name  = env.key
          value = env.value
        }
      }
      dynamic "env" {
        for_each = merge(
          { DB_PASSWORD = google_secret_manager_secret.database.secret_id },
          var.openai_key_added ? { OPENAI_API_KEY = google_secret_manager_secret.openai.secret_id } : {},
        )
        content {
          name = env.key
          value_source {
            secret_key_ref {
              secret  = env.value
              version = "latest"
            }
          }
        }
      }
    }
  }
  # GitHub Actions deploys new images (ci.tf).
  lifecycle {
    ignore_changes = [template[0].containers[0].image, client, client_version]
  }
  depends_on = [
    google_secret_manager_secret_iam_member.database, google_secret_manager_secret_iam_member.openai,
    google_secret_manager_secret_version.database, google_project_iam_member.sql,
  ]
}

# The worker has no public access: only the task identity may call it.
resource "google_cloud_run_v2_service_iam_member" "worker" {
  name     = google_cloud_run_v2_service.worker.name
  location = var.region
  role     = "roles/run.invoker"
  member   = google_service_account.tasks.member
}

resource "google_cloud_scheduler_job" "maintenance" {
  name             = "daily-maintenance"
  region           = var.region
  schedule         = "17 9 * * *"
  time_zone        = "Etc/UTC"
  attempt_deadline = "1800s"
  http_target {
    http_method = "POST"
    uri         = "${google_cloud_run_v2_service.worker.uri}/internal/maintenance"
    oidc_token {
      service_account_email = google_service_account.tasks.email
      audience              = google_cloud_run_v2_service.worker.uri
    }
  }
  depends_on = [google_project_service.api]
}

resource "google_cloud_run_v2_service" "api" {
  name     = "video-diary-api"
  location = var.region
  template {
    service_account = google_service_account.api.email
    scaling {
      # The smallest database accepts few connections; each instance opens up to 5.
      max_instance_count = 2
    }
    containers {
      image = var.image
      resources {
        limits = { cpu = "1", memory = "1Gi" }
      }
      env {
        name  = "ADMIN_EMAILS"
        value = var.admin_emails
      }
      env {
        name  = "FIREBASE_WEB_API_KEY"
        value = var.web_api_key
      }
      dynamic "env" {
        for_each = merge(local.server_env, {
          GOOGLE_CLOUD_PROJECT = var.project
          TASK_QUEUE           = google_cloud_tasks_queue.videos.name
          TASK_SERVICE_ACCOUNT = google_service_account.tasks.email
          WORKER_URL           = google_cloud_run_v2_service.worker.uri
        })
        content {
          name  = env.key
          value = env.value
        }
      }
      dynamic "env" {
        for_each = var.openai_key_added ? [google_secret_manager_secret.openai.secret_id] : []
        content {
          name = "OPENAI_API_KEY"
          value_source {
            secret_key_ref {
              secret  = env.value
              version = "latest"
            }
          }
        }
      }
      env {
        name = "DB_PASSWORD"
        value_source {
          secret_key_ref {
            secret  = google_secret_manager_secret.database.secret_id
            version = "latest"
          }
        }
      }
    }
  }
  # GitHub Actions deploys new images (ci.tf).
  lifecycle {
    ignore_changes = [template[0].containers[0].image, client, client_version]
  }
  depends_on = [
    google_secret_manager_secret_iam_member.database, google_secret_manager_secret_version.database,
    google_project_iam_member.sql, google_secret_manager_secret_iam_member.openai_api,
  ]
}

# Phones call the API directly; the server verifies the ID token of every request.
resource "google_cloud_run_v2_service_iam_member" "api" {
  name     = google_cloud_run_v2_service.api.name
  location = var.region
  role     = "roles/run.invoker"
  member   = "allUsers"
}

output "api_url" { value = google_cloud_run_v2_service.api.uri }
