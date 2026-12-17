terraform {
  backend "local" {}

  required_providers {
    docker = {
      source  = "kreuzwerker/docker"
      version = "~> 3.0"
    }
    local = {
      source  = "hashicorp/local"
      version = "~> 2.0"
    }
  }
}

locals {
  generated_dir = abspath("${path.module}/.generated")
}

resource "local_file" "otel" {
  filename = "${local.generated_dir}/otel-collector.yaml"
  content  = <<-YAML
receivers:
  otlp:
    protocols:
      http:
      grpc:
processors:
  batch: {}
exporters:
  prometheus:
    endpoint: 0.0.0.0:9464
service:
  pipelines:
    metrics:
      receivers: [otlp]
      processors: [batch]
      exporters: [prometheus]
YAML
}

resource "local_file" "prometheus" {
  filename = "${local.generated_dir}/prometheus.yml"
  content  = <<-YAML
global:
  scrape_interval: 10s
scrape_configs:
  - job_name: slotqueue-api
    metrics_path: /actuator/prometheus
    static_configs:
      - targets: ['slotqueue-api:8080', 'slotqueue-api-scheduler:8080']
  - job_name: otel-collector
    static_configs:
      - targets: ['slotqueue-otel:9464']
YAML
}

resource "local_file" "grafana_datasource" {
  filename = "${local.generated_dir}/prometheus-datasource.yaml"
  content  = <<-YAML
apiVersion: 1
datasources:
  - name: Prometheus
    type: prometheus
    access: proxy
    url: http://slotqueue-prometheus:9090
    isDefault: true
YAML
}

resource "local_file" "grafana_dashboard" {
  filename = "${local.generated_dir}/slotqueue-dashboard.json"
  content = jsonencode({
    title         = "SlotQueue"
    timezone      = "browser"
    schemaVersion = 39
    panels = [
      { title = "HTTP p95", type = "timeseries", targets = [{ expr = "histogram_quantile(0.95, sum(rate(http_server_requests_seconds_bucket[5m])) by (le))" }] },
      { title = "Booking conflicts", type = "timeseries", targets = [{ expr = "slotqueue_booking_conflicts_total" }] },
      { title = "Expired holds", type = "timeseries", targets = [{ expr = "slotqueue_holds_expired_total" }] },
      { title = "Waitlist promotions", type = "timeseries", targets = [{ expr = "slotqueue_waitlist_promotions_total" }] },
      { title = "Overlap violations", type = "stat", targets = [{ expr = "slotqueue_overlap_violations" }] }
    ]
  })
}

resource "local_file" "alerts" {
  filename = "${local.generated_dir}/alerts.yaml"
  content  = <<-YAML
groups:
  - name: slotqueue
    rules:
      - alert: OverlapDetected
        expr: slotqueue_overlap_violations > 0
        for: 1m
      - alert: HoldExpiryStalled
        expr: slotqueue_expiry_job_lag_seconds > 30
        for: 2m
      - alert: BookingLatencyHigh
        expr: histogram_quantile(0.95, sum(rate(http_server_requests_seconds_bucket[5m])) by (le)) > 0.8
        for: 5m
YAML
}

output "generated_dir" { value = local.generated_dir }
