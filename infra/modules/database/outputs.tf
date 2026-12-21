output "endpoint" {
  value = aws_db_instance.this.address
}

output "port" {
  value = aws_db_instance.this.port
}

output "db_name" {
  value = aws_db_instance.this.db_name
}

output "master_secret_arn" {
  description = "Secrets Manager secret holding the master credentials."
  value       = aws_db_instance.this.master_user_secret[0].secret_arn
}

output "master_username" {
  value = aws_db_instance.this.username
}

output "resource_id" {
  description = "DbiResourceId, used in rds-db:connect ARNs for IAM database auth."
  value       = aws_db_instance.this.resource_id
}
