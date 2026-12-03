-- The API connects as app_user: read/write data only, no schema changes
-- (docs/hld.md 3.2). Flyway runs as migrator. Both roles are created once per
-- database by api/db/bootstrap-roles.sql. Skipped where app_user doesn't exist
-- (local and test databases).
do $$
begin
    if exists (select 1 from pg_roles where rolname = 'app_user') then
        grant usage on schema public to app_user;
        grant select, insert, update, delete on all tables in schema public to app_user;
        revoke all on flyway_schema_history from app_user;
    end if;
end
$$;
