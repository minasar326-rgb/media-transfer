-- media-transfer schema (run once). Nothing here ever hard-deletes.
create table if not exists public.transfer_files(
  id text primary key,
  room text not null,
  name text not null,
  size bigint not null default 0,
  mime text,
  parts int not null default 1,
  has_thumb boolean not null default false,
  created_at timestamptz not null default now(),
  deleted_at timestamptz
);
create index if not exists transfer_files_room_idx on public.transfer_files(room);
alter table public.transfer_files enable row level security;
revoke all on public.transfer_files from anon, authenticated;

create or replace function public.tf_add(p_room text,p_id text,p_name text,p_size bigint,p_mime text,p_parts int,p_thumb boolean)
returns void language plpgsql security definer set search_path=public as $$
begin
  if p_room !~ '^[A-Z2-9]{8}$' then raise exception 'bad room'; end if;
  if p_id !~ '^[a-f0-9]{16,40}$' then raise exception 'bad id'; end if;
  if p_parts < 1 or p_parts > 200 then raise exception 'bad parts'; end if;
  insert into transfer_files(id,room,name,size,mime,parts,has_thumb)
  values(p_id,p_room,left(p_name,200),greatest(p_size,0),left(p_mime,100),p_parts,p_thumb)
  on conflict (id) do nothing;
end $$;

create or replace function public.tf_list(p_room text)
returns table(id text,name text,size bigint,mime text,parts int,has_thumb boolean,created_at timestamptz,deleted_at timestamptz)
language sql security definer set search_path=public as $$
  select id,name,size,mime,parts,has_thumb,created_at,deleted_at from transfer_files
  where room=p_room and p_room ~ '^[A-Z2-9]{8}$' order by created_at desc, name;
$$;

create or replace function public.tf_trash(p_room text,p_id text) returns void
language sql security definer set search_path=public as $$
  update transfer_files set deleted_at=now() where room=p_room and id=p_id;
$$;
create or replace function public.tf_restore(p_room text,p_id text) returns void
language sql security definer set search_path=public as $$
  update transfer_files set deleted_at=null where room=p_room and id=p_id;
$$;
create or replace function public.tf_usage() returns bigint
language sql security definer set search_path=public as $$
  select coalesce(sum(size),0)::bigint from transfer_files;
$$;
grant execute on function public.tf_add(text,text,text,bigint,text,int,boolean) to anon;
grant execute on function public.tf_list(text) to anon;
grant execute on function public.tf_trash(text,text) to anon;
grant execute on function public.tf_restore(text,text) to anon;
grant execute on function public.tf_usage() to anon;

insert into storage.buckets(id,name,public,file_size_limit)
values('transfers','transfers',true,52428800)
on conflict (id) do update set public=true, file_size_limit=52428800;

drop policy if exists "transfers anon insert" on storage.objects;
create policy "transfers anon insert" on storage.objects for insert to anon
  with check (bucket_id='transfers' and name ~ '^[A-Z2-9]{8}/[a-f0-9]{16,40}\.([0-9]{1,3}|t)$');
