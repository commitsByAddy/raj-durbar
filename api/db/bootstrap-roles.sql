-- Run ONCE per environment, as the RDS master user, before the API's first
-- start (docs/hld.md 3.2). The API can't start until these roles exist, so the
-- usual port-forward through a running API task (hld.md 3.3) isn't available
-- yet: run it as a one-off ECS task with the master secret (set up with
-- modules/api), e.g.  psql "host=<db-endpoint> dbname=rajdurbar user=<master> sslmode=verify-full" -f bootstrap-roles.sql
--
-- Both roles log in with IAM database authentication (rds_iam), so neither
-- has a password to store or rotate.

create role migrator login;
grant rds_iam to migrator;
grant create, usage on schema public to migrator;

create role app_user login;
grant rds_iam to app_user;
grant usage on schema public to app_user;

-- Tables Flyway creates later are readable and writable by app_user.
-- The RDS master user isn't a superuser: since PostgreSQL 16 it gets only
-- ADMIN on roles it creates, and changing migrator's default privileges needs
-- membership. Grant it to ourselves first (CI runs this as a non-superuser too).
grant migrator to current_user;
alter default privileges for role migrator in schema public
    grant select, insert, update, delete on tables to app_user;
