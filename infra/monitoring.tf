# Alerts by email: failed OpenAI requests, server errors and an unreachable API.

variable "alert_email" {
  description = "Address that receives the alerts"
  type        = string
}

resource "google_project_service" "monitoring" {
  service            = "monitoring.googleapis.com"
  disable_on_destroy = false
}

resource "google_monitoring_notification_channel" "email" {
  display_name = "Video Diary owner"
  type         = "email"
  labels       = { email_address = var.alert_email }
  depends_on   = [google_project_service.monitoring]
}

resource "google_monitoring_alert_policy" "openai" {
  display_name          = "OpenAI requests fail"
  combiner              = "OR"
  notification_channels = [google_monitoring_notification_channel.email.id]
  conditions {
    display_name = "The worker logged an OpenAI error"
    condition_matched_log {
      filter = "resource.type=\"cloud_run_revision\" AND textPayload:\"OpenAI returned\""
    }
  }
  alert_strategy {
    notification_rate_limit { period = "3600s" }
  }
  documentation {
    content = "See the worker log for the status and the error code. `credit_balance_exhausted` or `insufficient_quota`: add credit at platform.openai.com. Afterwards use \"Try again\" on the video in the app."
  }
}

resource "google_monitoring_alert_policy" "server_errors" {
  display_name          = "Server errors"
  combiner              = "OR"
  notification_channels = [google_monitoring_notification_channel.email.id]
  conditions {
    display_name = "A request was answered with 5xx"
    condition_matched_log {
      filter = "resource.type=\"cloud_run_revision\" AND httpRequest.status>=500"
    }
  }
  alert_strategy {
    notification_rate_limit { period = "3600s" }
  }
}

resource "google_monitoring_uptime_check_config" "api" {
  display_name = "Video Diary API"
  period       = "300s"
  timeout      = "30s"
  http_check {
    path         = "/health"
    port         = 443
    use_ssl      = true
    validate_ssl = true
  }
  monitored_resource {
    type = "uptime_url"
    labels = {
      project_id = var.project
      host       = trimprefix(google_cloud_run_v2_service.api.uri, "https://")
    }
  }
  depends_on = [google_project_service.monitoring]
}

resource "google_monitoring_alert_policy" "api_down" {
  display_name          = "API is unreachable"
  combiner              = "OR"
  notification_channels = [google_monitoring_notification_channel.email.id]
  conditions {
    display_name = "The health check fails"
    condition_threshold {
      filter          = "metric.type=\"monitoring.googleapis.com/uptime_check/check_passed\" AND metric.label.check_id=\"${google_monitoring_uptime_check_config.api.uptime_check_id}\" AND resource.type=\"uptime_url\""
      comparison      = "COMPARISON_GT"
      threshold_value = 1
      duration        = "300s"
      aggregations {
        alignment_period     = "1200s"
        per_series_aligner   = "ALIGN_NEXT_OLDER"
        cross_series_reducer = "REDUCE_COUNT_FALSE"
        group_by_fields      = ["resource.label.host"]
      }
    }
  }
}
