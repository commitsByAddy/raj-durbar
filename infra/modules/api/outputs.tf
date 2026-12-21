output "origin_domain" {
  description = "Express Mode endpoint hostname for CloudFront's /api/* origin. Empty until the service exists."
  value = local.create_service ? trimsuffix(
    replace(aws_ecs_express_gateway_service.api[0].ingress_paths[0].endpoint, "/^https?:\\/\\//", ""),
    "/"
  ) : ""
}

output "origin_verify_secret" {
  value     = random_password.origin_verify.result
  sensitive = true
}

output "cluster_name" {
  value = aws_ecs_cluster.this.name
}

output "service_arn" {
  value = local.create_service ? aws_ecs_express_gateway_service.api[0].service_arn : null
}

output "log_group" {
  value = aws_cloudwatch_log_group.api.name
}

output "task_role_arn" {
  value = aws_iam_role.task.arn
}

output "staff_password_secret_arn" {
  description = "Empty secret: put the Argon2id hash in it before the first deploy."
  value       = aws_secretsmanager_secret.staff_password_hash.arn
}

output "db_bootstrap_command" {
  description = "Runs api/db/bootstrap-roles.sql once, before the API's first start."
  value = join(" ", [
    "aws ecs run-task --cluster ${aws_ecs_cluster.this.name}",
    "--task-definition ${aws_ecs_task_definition.db_bootstrap.family}",
    "--launch-type FARGATE",
    "--network-configuration 'awsvpcConfiguration={subnets=[${join(",", var.subnet_ids)}],securityGroups=[${var.app_security_group_id}],assignPublicIp=ENABLED}'",
  ])
}
