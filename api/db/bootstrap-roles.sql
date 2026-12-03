-- Run ONCE per environment, as the RDS master user, before the API's first
-- start (docs/hld.md 3.2). Connect through the Session Manager port-forward
-- (hld.md 3.3), then:  psql -h localhost -p 15432 -U <master> -d rajdurbar -f bootstrap-roles.sql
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
alter default privileges for role migrator in schema public
    grant select, insert, update, delete on tables to app_user;
