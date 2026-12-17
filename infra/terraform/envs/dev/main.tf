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

module "network" {
  source = "../../modules/network"
}

module "data" {
  source         = "../../modules/data"
  pg_password    = var.pg_password
  pg_volume_name = "slotqueue_pg"
  network_name   = module.network.network_name
}

variable "pg_password" {
  type      = string
  sensitive = true
}

variable "seed_demo_password" {
  type      = string
  sensitive = true
  default   = ""
}

variable "grafana_password" {
  type      = string
  sensitive = true
}

module "compute" {
  source             = "../../modules/compute"
  network_name       = module.network.network_name
  container_prefix   = "slotqueue"
  api_port           = 18080
  web_port           = 13000
  db_password        = var.pg_password
  seed_demo_password = var.seed_demo_password
}

module "config" {
  source = "../../modules/config"
}

module "observability" {
  source           = "../../modules/observability"
  network_name     = module.network.network_name
  container_prefix = "slotqueue"
  grafana_password = var.grafana_password
  config_dir       = module.config.generated_dir
}
