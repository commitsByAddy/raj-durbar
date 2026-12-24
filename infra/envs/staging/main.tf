terraform {
  required_version = ">= 1.11.0"

  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 6.0"
    }
    random = {
      source  = "hashicorp/random"
      version = "~> 3.6"
    }
  }

  # Values for bucket come from backend.hcl (terraform init -backend-config=backend.hcl).
  backend "s3" {
    key          = "envs/staging/terraform.tfstate"
    region       = "eu-west-2"
    encrypt      = true
    use_lockfile = true
  }
}

provider "aws" {
  region = local.region

  default_tags {
    tags = {
      Project     = "raj-durbar"
      Environment = "staging"
      ManagedBy   = "terraform"
    }
  }
}

locals {
  region   = "eu-west-2"
  name     = "rajdurbar-staging"
  domain   = "rajdurbar.co.uk"
  hostname = "staging.${local.domain}"

  # Serve staging at staging.rajdurbar.co.uk. Needs envs/shared applied, the
  # GoDaddy nameservers moved to Route 53, and the certificate ISSUED
  # (runbook step 8). Kept in the file, not passed with -var, so later applies
  # don't undo it.
  use_custom_domain = false

  # First API image to run: a git SHA already pushed to ECR. Empty = no ECS
  # service yet (roles, secrets and logs are still created). Before setting it,
  # fill the staff password secret and run db_bootstrap_command once.
  # deploy.yml pushes every tested commit to ECR as <sha> and, once the service
  # exists, rolls it out; it does not change this value.
  api_image_tag = "2bc58c6d411c89de1e77015d3042f8af4293e12f"
}

data "aws_caller_identity" "current" {}

# The zone and certificate come from envs/shared's state, so staging always
# uses exactly the certificate shared issued. (A lookup by domain name could
# pick any newer certificate for rajdurbar.co.uk, even one without staging.)
# Bucket name follows the bootstrap's "<project>-tfstate-<account id>".
data "terraform_remote_state" "shared" {
  count   = local.use_custom_domain ? 1 : 0
  backend = "s3"

  config = {
    bucket = "rajdurbar-tfstate-${data.aws_caller_identity.current.account_id}"
    key    = "envs/shared/terraform.tfstate"
    region = local.region
  }

  lifecycle {
    postcondition {
      condition     = try(self.outputs.certificate_arn, null) != null
      error_message = "envs/shared has no issued certificate yet. Set issue_certificate = true there and apply it first (runbook step 6)."
    }
  }
}

module "network" {
  source     = "../../modules/network"
  name       = local.name
  region     = local.region
  cidr_block = "10.20.0.0/16"
}

module "database" {
  source              = "../../modules/database"
  name                = local.name
  subnet_ids          = module.network.private_subnet_ids
  security_group_id   = module.network.db_security_group_id
  deletion_protection = false # staging can be rebuilt; production sets true
  apply_immediately   = true  # staging does not wait for the maintenance window
}

module "ecr" {
  source = "../../modules/ecr"
  name   = "${local.name}-api"
}

module "api" {
  source = "../../modules/api"
  name   = local.name
  image  = local.api_image_tag == "" ? "" : "${module.ecr.repository_url}:${local.api_image_tag}"

  # Same name the bootstrap gives it ("<project>-workload-boundary" under /rajdurbar/).
  permissions_boundary_arn = "arn:aws:iam::${data.aws_caller_identity.current.account_id}:policy/rajdurbar/rajdurbar-workload-boundary"

  vpc_cidr_block        = module.network.vpc_cidr_block
  subnet_ids            = module.network.public_subnet_ids
  app_security_group_id = module.network.app_security_group_id

  db_endpoint          = module.database.endpoint
  db_port              = module.database.port
  db_name              = module.database.db_name
  db_resource_id       = module.database.resource_id
  db_master_username   = module.database.master_username
  db_master_secret_arn = module.database.master_secret_arn
  db_bootstrap_sql     = file("${path.module}/../../../api/db/bootstrap-roles.sql")

  email_domain       = local.domain
  email_from_address = "info@${local.domain}"
  # The email header image is on this site. module.web.site_url would make a
  # cycle (the web module already uses the API address), so the CloudFront
  # address of staging is written here.
  email_asset_base_url = local.use_custom_domain ? "https://${local.hostname}" : "https://d21cip6fvmhi1m.cloudfront.net"
}

module "web" {
  source = "../../modules/web"
  name   = local.name

  # /api/* goes to the API once its service exists; until then the site is static only.
  api_origin_domain    = module.api.origin_domain
  origin_verify_secret = module.api.origin_verify_secret

  aliases             = local.use_custom_domain ? [local.hostname] : []
  acm_certificate_arn = local.use_custom_domain ? data.terraform_remote_state.shared[0].outputs.certificate_arn : ""
}

# The API module gets the CloudFront address as text (email_asset_base_url),
# because an output of module.web would make a cycle. A check is not a
# dependency, so it can compare the two: if the distribution is ever replaced,
# the plan warns that the email header image address is out of date.
check "email_asset_base_url_matches_site" {
  assert {
    condition     = local.use_custom_domain || module.web.site_url == "https://d21cip6fvmhi1m.cloudfront.net"
    error_message = "The staging CloudFront address changed. Update email_asset_base_url in infra/envs/staging/main.tf to ${module.web.site_url}."
  }
}

resource "aws_route53_record" "staging" {
  for_each = local.use_custom_domain ? toset(["A", "AAAA"]) : toset([])

  zone_id = data.terraform_remote_state.shared[0].outputs.zone_id
  name    = local.hostname
  type    = each.value

  alias {
    name                   = module.web.distribution_domain_name
    zone_id                = module.web.distribution_hosted_zone_id
    evaluate_target_health = false
  }
}

output "site_url" {
  value = module.web.site_url
}

output "site_bucket" {
  value = module.web.site_bucket
}

output "cloudfront_distribution_id" {
  value = module.web.distribution_id
}

output "ecr_repository_url" {
  value = module.ecr.repository_url
}

output "db_endpoint" {
  value = module.database.endpoint
}

output "api_cluster_name" {
  value = module.api.cluster_name
}

output "api_log_group" {
  value = module.api.log_group
}

output "staff_password_secret_arn" {
  value = module.api.staff_password_secret_arn
}

output "db_bootstrap_command" {
  value = module.api.db_bootstrap_command
}

output "db_master_secret_arn" {
  value = module.database.master_secret_arn
}
