variable "name" {
  description = "Prefix for resource names, e.g. rajdurbar-staging."
  type        = string
}

variable "image" {
  description = "Image for the FIRST deploy (<ecr url>:<git sha>). Empty = no service yet. Later deploys come from deploy.yml, not Terraform."
  type        = string
  default     = ""
}

# --- IAM guardrails (infra/bootstrap/github_oidc.tf) ---

variable "iam_role_path" {
  description = "Workload roles live under this path: the deploy role may only create, and pass, roles there."
  type        = string
  default     = "/rajdurbar/"
}

variable "permissions_boundary_arn" {
  description = "Workload permissions boundary from infra/bootstrap (workload_boundary_arn output). The deploy role can only create roles that carry it."
  type        = string
}

# --- Network ---

variable "vpc_cidr_block" {
  type = string
}

variable "subnet_ids" {
  description = "Public subnets for the load balancer and tasks."
  type        = list(string)
}

variable "app_security_group_id" {
  type = string
}

# --- Sizing ---

variable "cpu" {
  type    = string
  default = "512"
}

variable "memory" {
  type    = string
  default = "1024"
}

variable "container_port" {
  type    = number
  default = 8080
}

variable "min_tasks" {
  description = "Keep at 1. Parking staging at 0 is manual: CPU scaling never starts a task from zero, so set it back to 1 by hand."
  type        = number
  default     = 1
}

variable "max_tasks" {
  type    = number
  default = 2
}

variable "log_retention_days" {
  type    = number
  default = 30
}

# --- Database ---

variable "db_endpoint" {
  type = string
}

variable "db_port" {
  type    = number
  default = 5432
}

variable "db_name" {
  type = string
}

variable "db_resource_id" {
  description = "RDS DbiResourceId, used in rds-db:connect ARNs."
  type        = string
}

variable "db_master_username" {
  type = string
}

variable "db_master_secret_arn" {
  description = "RDS-managed master secret. Only the one-off db-bootstrap task reads it."
  type        = string
}

variable "db_app_user" {
  type    = string
  default = "app_user"
}

variable "db_migrator_user" {
  type    = string
  default = "migrator"
}

variable "db_bootstrap_sql" {
  description = "Contents of api/db/bootstrap-roles.sql."
  type        = string
}

# --- Email ---

variable "email_domain" {
  description = "SES domain identity (created in envs/shared)."
  type        = string
}

variable "email_asset_base_url" {
  description = "Website address for the images in the guest emails, for example https://rajdurbar.co.uk (no / at the end)."
  type        = string

  validation {
    condition     = can(regex("^https://[^/]+$", var.email_asset_base_url))
    error_message = "Use https:// and a host name only, with no path and no / at the end."
  }
}

variable "email_from_address" {
  description = "The only From address the API may send as (bare address; a \"Name <address>\" form is also allowed). Must match app.email.from in application.yml."
  type        = string
}
