variable "region" {
  description = "Home region for everything (London)."
  type        = string
  default     = "eu-west-2"
}

variable "project" {
  description = "Short name used in resource names."
  type        = string
  default     = "rajdurbar"
}

variable "github_oidc_sub_prefix" {
  description = <<-EOT
    Start of the "sub" claim in this repo's GitHub OIDC tokens, without the
    trailing ":". The repo uses immutable subjects (owner and repo IDs), so a
    renamed or re-created repo can't reuse the roles. Check with:
    gh api repos/OWNER/REPO/actions/oidc/customization/sub
  EOT
  type        = string
  default     = "repo:commitsByAddy@35807082/raj-durbar@1433517549"

  validation {
    condition     = startswith(var.github_oidc_sub_prefix, "repo:") && !endswith(var.github_oidc_sub_prefix, ":")
    error_message = "Use the sub_claim_prefix value, e.g. repo:owner@123/name@456, with no trailing colon."
  }
}

variable "alert_emails" {
  description = "Who receives budget alerts."
  type        = list(string)

  validation {
    condition     = length(var.alert_emails) > 0 && alltrue([for e in var.alert_emails : can(regex("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", e))])
    error_message = "Provide at least one valid email address."
  }
}

variable "budget_thresholds_usd" {
  description = "Monthly spend (USD) at which to email."
  type        = list(number)
  default     = [20, 40]
}
