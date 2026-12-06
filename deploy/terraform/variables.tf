variable "env" {
  type = string
}

variable "region" {
  type    = string
  default = "us-west-2"
}

variable "vpc_cidr" {
  type    = string
  default = "10.20.0.0/16"
}

variable "worker_count" {
  type    = number
  default = 3
}

variable "control_plane_type" {
  type    = string
  default = "t3.large"
}

variable "worker_type" {
  type    = string
  default = "m6i.xlarge"
}

variable "ssh_key_name" {
  type = string
}

variable "admin_cidr" {
  description = "CIDR allowed to SSH and reach the Kubernetes API"
  type        = string
}
