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

variable "api_port" {
  type    = number
  default = 8080
}

variable "web_port" {
  type    = number
  default = 3000
}

variable "db_password" {
  type      = string
  sensitive = true
}

variable "seed_demo_password" {
  type      = string
  sensitive = true
  default   = ""
}

locals {
  api_env = [
    "SPRING_DATASOURCE_URL=jdbc:postgresql://slotqueue-postgres:5432/slotqueue",
    "SPRING_DATASOURCE_USERNAME=slotqueue",
    "SPRING_DATASOURCE_PASSWORD=${var.db_password}",
    "SPRING_DATA_REDIS_HOST=slotqueue-redis",
    "SPRING_DATA_REDIS_PORT=6379",
    "SLOTQUEUE_SEED_DEMO=true",
    "SEED_DEMO_PASSWORD=${var.seed_demo_password}",
  ]
}

resource "docker_image" "api" {
  name = "${var.container_prefix}-api:local"
  build {
    context = abspath("${path.module}/../../../../services/api")
  }
}

resource "docker_image" "web" {
  name = "${var.container_prefix}-web:local"
  build {
    context = abspath("${path.module}/../../../../apps/web")
  }
}

resource "docker_container" "api" {
  name  = "${var.container_prefix}-api"
  image = docker_image.api.image_id
  env   = concat(local.api_env, ["SLOTQUEUE_SCHEDULER_ENABLED=false"])
  ports {
    internal = 8080
    external = var.api_port
    ip       = "127.0.0.1"
  }
  networks_advanced { name = var.network_name }
}

resource "docker_container" "api_scheduler" {
  name  = "${var.container_prefix}-api-scheduler"
  image = docker_image.api.image_id
  env   = concat(local.api_env, ["SLOTQUEUE_SCHEDULER_ENABLED=true"])
  networks_advanced { name = var.network_name }
}

resource "docker_container" "web" {
  name  = "${var.container_prefix}-web"
  image = docker_image.web.image_id
  env   = ["NEXT_PUBLIC_API_URL=http://127.0.0.1:${var.api_port}"]
  ports {
    internal = 3000
    external = var.web_port
    ip       = "127.0.0.1"
  }
  networks_advanced { name = var.network_name }
}
