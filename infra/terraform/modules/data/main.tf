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

variable "pg_password" {
  type      = string
  sensitive = true
}

# Volumen Postgres gestionado en envs/data (sobrevive al destroy de dev).
# Este módulo solo lo monta por nombre.
variable "pg_volume_name" {
  type    = string
  default = "slotqueue_pg"
}

variable "network_name" {
  type = string
}

resource "docker_container" "postgres" {
  name  = "slotqueue-postgres"
  image = "postgres:16"
  ports {
    internal = 5432
    external = 54321
    ip       = "127.0.0.1"
  }
  volumes {
    volume_name    = var.pg_volume_name
    container_path = "/var/lib/postgresql/data"
  }
  env = [
    "POSTGRES_PASSWORD=${var.pg_password}",
    "POSTGRES_USER=slotqueue",
    "POSTGRES_DB=slotqueue",
  ]
  networks_advanced {
    name = var.network_name
  }
}

resource "docker_container" "redis" {
  name  = "slotqueue-redis"
  image = "redis:7"
  ports {
    internal = 6379
    external = 63791
    ip       = "127.0.0.1"
  }
  volumes {
    volume_name    = docker_volume.redis_data.name
    container_path = "/data"
  }
  networks_advanced {
    name = var.network_name
  }
}

resource "docker_volume" "redis_data" {
  name = "slotqueue_redis_dev"
}
