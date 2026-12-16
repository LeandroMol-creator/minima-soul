-- Apenas no SQL Editor do projeto minima-soul-dev (tjfsmxzygsuulqcrbrwf).
-- Substitua SOMENTE o identificador entre aspas pelo UID da sua própria conta confirmada.
do $$
declare
  chosen uuid := 'COLE_O_UID_DA_SUA_CONTA_DEV';
  account_email text;
begin
  if not exists (select 1 from information_schema.columns where table_schema='public' and table_name='site_admins' and column_name='user_id') then
    raise exception 'Painel DEV não configurado';
  end if;
  if exists (select 1 from public.site_admins) then raise exception 'Já existe um administrador'; end if;
  select email into strict account_email from auth.users where id=chosen and email_confirmed_at is not null and email is not null and deleted_at is null;
  insert into public.site_admins(email,user_id) values(account_email,chosen);
end $$;
select count(*) as administradores from public.site_admins;