# Spring Boot API on ECS Fargate (Express Mode). Express Mode creates and runs
# the load balancer, HTTPS listener, certificate, target group and auto scaling
# for us; this module adds the roles, secrets, logs and network rule around it.
#
# Traffic path: CloudFront -> Express ALB (public HTTPS, *.on.aws) -> task.
# The API rejects any request without CloudFront's X-Origin-Verify header, so
# calling the ALB address directly gets nowhere (hld.md 5).
#
# The service is only created once `image` is set: there is nothing to run
# before the first image is in ECR. Roles, secrets and logs exist before that,
# so the secrets can be filled in and the DB roles bootstrapped first.

data "aws_caller_identity" "current" {}
data "aws_region" "current" {}

locals {
  account_id     = data.aws_caller_identity.current.account_id
  region         = data.aws_region.current.region
  create_service = var.image != ""

  # IAM database auth: one dbuser ARN per Postgres role (api/db/bootstrap-roles.sql).
  db_user_arns = [
    for user in [var.db_app_user, var.db_migrator_user] :
    "arn:aws:rds-db:${local.region}:${local.account_id}:dbuser:${var.db_resource_id}/${user}"
  ]

  ses_identity_arn = "arn:aws:ses:${local.region}:${local.account_id}:identity/${var.email_domain}"
}

resource "aws_ecs_cluster" "this" {
  name = var.name

  setting {
    name  = "containerInsights"
    value = "disabled" # CloudWatch Container Insights costs extra; logs are enough for now
  }
}

resource "aws_cloudwatch_log_group" "api" {
  name              = "/ecs/${var.name}-api"
  retention_in_days = var.log_retention_days
}

# --- Secrets -----------------------------------------------------------------

# CloudFront sends this as X-Origin-Verify and the API checks it. CloudFront's
# custom header needs the plain value, so it is in Terraform state (encrypted,
# private bucket); everything else stays out of state.
resource "random_password" "origin_verify" {
  length  = 48
  special = false
}

resource "aws_secretsmanager_secret" "origin_verify" {
  name                    = "${var.name}/api/origin-verify"
  description             = "X-Origin-Verify header value shared by CloudFront and the API."
  recovery_window_in_days = 7
}

resource "aws_secretsmanager_secret_version" "origin_verify" {
  secret_id     = aws_secretsmanager_secret.origin_verify.id
  secret_string = random_password.origin_verify.result
}

# Argon2id hash of the staff password. Terraform creates the empty secret; the
# value is set by hand so it never enters state:
#   aws secretsmanager put-secret-value --secret-id <staff_password_secret_arn> \
#     --secret-string "$(cd api && ./gradlew -q hashStaffPassword)"
# The task can't start until the secret has a value.
resource "aws_secretsmanager_secret" "staff_password_hash" {
  name                    = "${var.name}/api/staff-password-hash"
  description             = "Argon2id hash of the shared staff password (from ./gradlew hashStaffPassword)."
  recovery_window_in_days = 7
}

# --- IAM ---------------------------------------------------------------------

data "aws_iam_policy_document" "ecs_tasks_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
    condition {
      test     = "StringEquals"
      variable = "aws:SourceAccount"
      values   = [local.account_id]
    }
    condition {
      test     = "ArnLike"
      variable = "aws:SourceArn"
      values   = ["arn:aws:ecs:${local.region}:${local.account_id}:*"]
    }
  }
}

# Execution role: used by ECS itself to pull the image, write logs and read the
# secrets into the container's environment.
resource "aws_iam_role" "execution" {
  name                 = "${var.name}-api-execution"
  path                 = var.iam_role_path
  permissions_boundary = var.permissions_boundary_arn
  assume_role_policy   = data.aws_iam_policy_document.ecs_tasks_assume.json
}

resource "aws_iam_role_policy_attachment" "execution" {
  role       = aws_iam_role.execution.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

data "aws_iam_policy_document" "execution_secrets" {
  statement {
    sid     = "ReadApiSecrets"
    actions = ["secretsmanager:GetSecretValue"]
    resources = [
      aws_secretsmanager_secret.origin_verify.arn,
      aws_secretsmanager_secret.staff_password_hash.arn,
    ]
  }
}

resource "aws_iam_role_policy" "execution_secrets" {
  name   = "read-api-secrets"
  role   = aws_iam_role.execution.id
  policy = data.aws_iam_policy_document.execution_secrets.json
}

# Task role: what the running API may do. IAM DB auth for app_user and
# migrator, and sending email from the SES domain identity as info@ only.
resource "aws_iam_role" "task" {
  name                 = "${var.name}-api-task"
  path                 = var.iam_role_path
  permissions_boundary = var.permissions_boundary_arn
  assume_role_policy   = data.aws_iam_policy_document.ecs_tasks_assume.json
}

data "aws_iam_policy_document" "task" {
  statement {
    sid       = "DatabaseIamAuth"
    actions   = ["rds-db:connect"]
    resources = local.db_user_arns
  }

  statement {
    sid       = "SendGuestEmails"
    actions   = ["ses:SendEmail"]
    resources = [local.ses_identity_arn]
    # The app sends From "Raj Durbar <info@...>", so allow the bare address and
    # the display-name form, whichever way SES evaluates the key.
    condition {
      test     = "StringLike"
      variable = "ses:FromAddress"
      values   = [var.email_from_address, "*<${var.email_from_address}>"]
    }
  }
}

resource "aws_iam_role_policy" "task" {
  name   = "api"
  role   = aws_iam_role.task.id
  policy = data.aws_iam_policy_document.task.json
}

# Infrastructure role: lets ECS Express Mode create and manage the ALB,
# listener, certificate, security groups and scaling on our behalf.
data "aws_iam_policy_document" "ecs_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ecs.amazonaws.com"]
    }
    condition {
      test     = "StringEquals"
      variable = "aws:SourceAccount"
      values   = [local.account_id]
    }
  }
}

resource "aws_iam_role" "infrastructure" {
  name                 = "${var.name}-api-infrastructure"
  path                 = var.iam_role_path
  permissions_boundary = var.permissions_boundary_arn
  assume_role_policy   = data.aws_iam_policy_document.ecs_assume.json
}

resource "aws_iam_role_policy_attachment" "infrastructure" {
  role       = aws_iam_role.infrastructure.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSInfrastructureRoleforExpressGatewayServices"
}

# --- Network -----------------------------------------------------------------

# The app security group (modules/network) has no ingress of its own. Express
# Mode's ALB lives in the same VPC, so allow the container port from inside the
# VPC only. Nothing outside the VPC can reach the tasks directly.
resource "aws_vpc_security_group_ingress_rule" "app_from_vpc" {
  security_group_id = var.app_security_group_id
  description       = "API port from the Express Mode load balancer (in this VPC)"
  cidr_ipv4         = var.vpc_cidr_block
  ip_protocol       = "tcp"
  from_port         = var.container_port
  to_port           = var.container_port
}

# --- Service -----------------------------------------------------------------

resource "aws_ecs_express_gateway_service" "api" {
  count = local.create_service ? 1 : 0

  service_name            = "${var.name}-api"
  cluster                 = aws_ecs_cluster.this.name
  execution_role_arn      = aws_iam_role.execution.arn
  infrastructure_role_arn = aws_iam_role.infrastructure.arn
  task_role_arn           = aws_iam_role.task.arn

  cpu              = var.cpu
  memory           = var.memory
  cpu_architecture = "ARM64" # Graviton, cheaper per vCPU (hld.md 2.2)

  # Readiness only passes once Flyway has run and the DB pool is up.
  health_check_path = "/actuator/health/readiness"

  # Public subnets: Express Mode makes an internet-facing ALB and gives the
  # tasks public IPs (no NAT Gateway in this VPC, see modules/network).
  network_configuration {
    subnets         = var.subnet_ids
    security_groups = [var.app_security_group_id]
  }

  scaling_target {
    min_task_count            = var.min_tasks
    max_task_count            = var.max_tasks
    auto_scaling_metric       = "AVERAGE_CPU"
    auto_scaling_target_value = 70
  }

  primary_container {
    image          = var.image
    container_port = var.container_port

    aws_logs_configuration {
      log_group         = aws_cloudwatch_log_group.api.name
      log_stream_prefix = "api"
    }

    # IAM auth through the AWS Advanced JDBC Wrapper: no DB password (hld.md 3.2).
    environment {
      name  = "DB_URL"
      value = "jdbc:aws-wrapper:postgresql://${var.db_endpoint}:${var.db_port}/${var.db_name}?wrapperPlugins=iam&sslmode=verify-full"
    }
    environment {
      name  = "DB_USER"
      value = var.db_app_user
    }
    environment {
      name  = "FLYWAY_USER"
      value = var.db_migrator_user
    }
    environment {
      name  = "EMAIL_SENDER"
      value = "ses"
    }
    environment {
      # The website address for the images in the emails (web/public/email/).
      name  = "EMAIL_ASSET_BASE_URL"
      value = var.email_asset_base_url
    }

    secret {
      name       = "ORIGIN_VERIFY_SECRET"
      value_from = aws_secretsmanager_secret.origin_verify.arn
    }
    secret {
      name       = "STAFF_PASSWORD_HASH"
      value_from = aws_secretsmanager_secret.staff_password_hash.arn
    }
  }

  wait_for_steady_state = true

  lifecycle {
    # deploy.yml rolls out new images by commit SHA. `image` here only seeds
    # the first deploy, so a later apply doesn't roll production back.
    ignore_changes = [primary_container[0].image]
  }

  depends_on = [
    aws_iam_role_policy_attachment.execution,
    aws_iam_role_policy.execution_secrets,
    aws_iam_role_policy.task,
    aws_iam_role_policy_attachment.infrastructure,
    aws_vpc_security_group_ingress_rule.app_from_vpc,
  ]
}

# --- One-off DB admin task ---------------------------------------------------

# Runs api/db/bootstrap-roles.sql as the RDS master user, once per environment,
# before the API's first start (the API can't start until its roles exist).
# Run it with the `db_bootstrap_command` output. Uses the official Postgres
# image and downloads the RDS CA bundle so the connection is verify-full.
#
# Its own execution role: only this task may read the RDS master secret, never
# the long-running API.
resource "aws_iam_role" "db_bootstrap_execution" {
  name                 = "${var.name}-db-bootstrap-execution"
  path                 = var.iam_role_path
  permissions_boundary = var.permissions_boundary_arn
  assume_role_policy   = data.aws_iam_policy_document.ecs_tasks_assume.json
}

resource "aws_iam_role_policy_attachment" "db_bootstrap_execution" {
  role       = aws_iam_role.db_bootstrap_execution.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

data "aws_iam_policy_document" "db_bootstrap_secret" {
  statement {
    sid       = "ReadDbMasterSecret"
    actions   = ["secretsmanager:GetSecretValue"]
    resources = [var.db_master_secret_arn]
  }
}

resource "aws_iam_role_policy" "db_bootstrap_secret" {
  name   = "read-db-master-secret"
  role   = aws_iam_role.db_bootstrap_execution.id
  policy = data.aws_iam_policy_document.db_bootstrap_secret.json
}
resource "aws_ecs_task_definition" "db_bootstrap" {
  family                   = "${var.name}-db-bootstrap"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = "256"
  memory                   = "512"
  execution_role_arn       = aws_iam_role.db_bootstrap_execution.arn

  runtime_platform {
    operating_system_family = "LINUX"
    cpu_architecture        = "ARM64"
  }

  container_definitions = jsonencode([{
    name      = "psql"
    image     = "public.ecr.aws/docker/library/postgres:17-alpine"
    essential = true
    command = ["sh", "-c", join(" && ", [
      "wget -qO /tmp/rds-ca.pem https://truststore.pki.rds.amazonaws.com/${local.region}/${local.region}-bundle.pem",
      "printf '%s' \"$BOOTSTRAP_SQL\" | psql -v ON_ERROR_STOP=1 \"host=${var.db_endpoint} port=${var.db_port} dbname=${var.db_name} sslmode=verify-full sslrootcert=/tmp/rds-ca.pem\"",
    ])]
    environment = [
      { name = "PGUSER", value = var.db_master_username },
      { name = "BOOTSTRAP_SQL", value = var.db_bootstrap_sql },
    ]
    secrets = [
      { name = "PGPASSWORD", valueFrom = "${var.db_master_secret_arn}:password::" },
    ]
    logConfiguration = {
      logDriver = "awslogs"
      options = {
        awslogs-group         = aws_cloudwatch_log_group.api.name
        awslogs-region        = local.region
        awslogs-stream-prefix = "db-bootstrap"
      }
    }
  }])
}
