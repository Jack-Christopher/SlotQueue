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

resource "docker_network" "slotqueue" {
  name = "slotqueue"
}

output "network_name" {
  value = docker_network.slotqueue.name
}
