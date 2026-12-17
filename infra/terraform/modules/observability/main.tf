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

variable "network_name" {
  type = string
}

variable "container_prefix" {
  type    = string
  default = "slotqueue"
}

variable "grafana_user" {
  type    = string
  default = "slotqueue"
}

variable "grafana_password" {
  type      = string
  sensitive = true
}

variable "grafana_port" {
  type    = number
  default = 3001
}

variable "config_dir" {
  type = string
}

resource "docker_container" "otel" {
  name    = "${var.container_prefix}-otel"
  image   = "otel/opentelemetry-collector:0.104.0"
  command = ["--config=/etc/otel/otel-collector.yaml"]
  env     = []
  volumes {
    host_path      = "${var.config_dir}/otel-collector.yaml"
    container_path = "/etc/otel/otel-collector.yaml"
  }
  networks_advanced { name = var.network_name }
}

resource "docker_container" "prometheus" {
  name  = "${var.container_prefix}-prometheus"
  image = "prom/prometheus:v2.54.1"
  ports {
    internal = 9090
    external = 9090
    ip       = "127.0.0.1"
  }
  volumes {
    host_path      = "${var.config_dir}/prometheus.yml"
    container_path = "/etc/prometheus/prometheus.yml"
  }
  networks_advanced { name = var.network_name }
}

resource "docker_container" "grafana" {
  name  = "${var.container_prefix}-grafana"
  image = "grafana/grafana:11.1.4"
  env = [
    "GF_SECURITY_ADMIN_USER=${var.grafana_user}",
    "GF_SECURITY_ADMIN_PASSWORD=${var.grafana_password}",
  ]
  ports {
    internal = 3000
    external = var.grafana_port
    ip       = "127.0.0.1"
  }
  volumes {
    host_path      = "${var.config_dir}/prometheus-datasource.yaml"
    container_path = "/etc/grafana/provisioning/datasources/prometheus-datasource.yaml"
  }
  volumes {
    host_path      = "${var.config_dir}/slotqueue-dashboard.json"
    container_path = "/var/lib/grafana/dashboards/slotqueue-dashboard.json"
  }
  networks_advanced { name = var.network_name }
}
