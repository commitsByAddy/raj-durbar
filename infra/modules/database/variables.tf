variable "name" {
  type = string
}

variable "subnet_ids" {
  type = list(string)
}

variable "security_group_id" {
  type = string
}

variable "engine_major_version" {
  type    = string
  default = "17"
}

variable "instance_class" {
  type    = string
  default = "db.t4g.micro"
}

variable "db_name" {
  type    = string
  default = "rajdurbar"
}

variable "master_username" {
  type    = string
  default = "rajdurbar_admin"
}

variable "multi_az" {
  type    = bool
  default = false
}

variable "backup_retention_days" {
  type    = number
  default = 7
}

variable "apply_immediately" {
  description = "true: apply changes now. false: apply them in the maintenance window. Use false for production."
  type        = bool
  default     = false
}

variable "deletion_protection" {
  description = "true for production; staging can be torn down freely."
  type        = bool
  default     = true
}
