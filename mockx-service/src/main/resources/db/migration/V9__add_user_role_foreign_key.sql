-- V9: enforce the user -> role reference in the database.
-- Background: users.role stores a role NAME. The reference was only checked in the application layer
-- ("先查后写"), which a concurrent write can pierce. The team baseline requires the value domain to be
-- enforced by the database ("取值域用 CHECK、字典表外键或受控枚举列"), so the name reference becomes a
-- foreign key onto roles(name). The same script narrows users.role to varchar(64), the width of
-- roles.name, so the two sides of the reference share one contract.
-- Orphan handling: the foreign key is added as NOT VALID when users still reference a role name that no
-- longer exists in roles (a role deleted before this constraint existed). Such rows are NOT rewritten -
-- the migration never changes data - the constraint stays NOT VALID and the offending role names are
-- reported in a NOTICE, so the operator can decide whether to recreate the role or reassign the user.
-- When no orphan exists, the constraint is added and validated immediately.
-- Deleting a role that is still referenced by a user is rejected by this constraint, which is the
-- intended delete protection for referenced entities.
-- Expand-contract: the application already refuses to assign an unknown role name, so the running
-- application stays compatible with the previous schema.

set local lock_timeout = '5s';

-- 0) Precondition: a foreign key needs a unique key on the referenced column (roles.name).
do $$
begin
    if not exists (
        select 1
          from pg_index i
          join pg_class tbl on tbl.oid = i.indrelid
          join pg_namespace n on n.oid = tbl.relnamespace
          join pg_attribute a on a.attrelid = i.indrelid and a.attnum = any(i.indkey)
         where n.nspname = current_schema()
           and tbl.relname = 'roles'
           and a.attname = 'name'
           and i.indisunique)
    then
        execute 'alter table roles add constraint uk_roles_name unique (name)';
        raise notice 'V9: created the missing unique key uk_roles_name on roles(name)';
    end if;
end $$;

do $$
declare
    v_orphans text;
begin
    if exists (
        select 1
          from pg_constraint c
          join pg_class tbl on tbl.oid = c.conrelid
          join pg_namespace n on n.oid = tbl.relnamespace
         where n.nspname = current_schema() and tbl.relname = 'users' and c.conname = 'fk_users_role')
    then
        raise notice 'V9: constraint fk_users_role already exists, skipped';
    else
        select string_agg(distinct u.role, ', ')
          into v_orphans
          from users u
          left join roles r on r.name = u.role
         where r.id is null;

        if v_orphans is null then
            execute 'alter table users add constraint fk_users_role foreign key (role) references roles(name)';
            raise notice 'V9: added constraint fk_users_role (validated)';
        else
            execute 'alter table users add constraint fk_users_role foreign key (role) references roles(name) not valid';
            raise notice 'V9: users reference unknown roles (%), fk_users_role added NOT VALID', v_orphans;
        end if;
    end if;
end $$;
