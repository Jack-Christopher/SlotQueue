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

variable "seed_demo_password" {
  type      = string
  sensitive = true
  default   = ""
}

resource "local_file" "env" {
  content  = "POSTGRES_PASSWORD=${var.pg_password}\nSEED_DEMO_PASSWORD=${var.seed_demo_password}\nSLOTQUEUE_DB_URL=jdbc:postgresql://postgres:5432/slotqueue\nSEED_DEMO=true\nSCHEDULER_ENABLED=false\n"
  filename = "${path.module}/../.env"
}

resource "docker_volume" "pg_data" {
  name = "slotqueue_pg"
}
