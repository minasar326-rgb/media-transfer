alter table public.transfer_files add column if not exists device text;
create table if not exists public.transfer_devices(
  room text not null, device text not null, name text not null,
  state text, done int not null default 0, total int not null default 0,
  first_seen timestamptz not null default now(), last_seen timestamptz not null default now(),
  primary key(room,device));
alter table public.transfer_devices enable row level security;
revoke all on public.transfer_devices from anon, authenticated;
drop function if exists public.tf_add(text,text,text,bigint,text,int,boolean);
create or replace function public.tf_add(p_room text,p_id text,p_name text,p_size bigint,p_mime text,p_parts int,p_thumb boolean,p_device text default null)
returns void language plpgsql security definer set search_path=public as $$
begin
  if p_room !~ '^[A-Z2-9]{8}$' then raise exception 'bad room'; end if;
  if p_id !~ '^[a-f0-9]{16,40}$' then raise exception 'bad id'; end if;
  if p_parts < 1 or p_parts > 200 then raise exception 'bad parts'; end if;
  insert into transfer_files(id,room,name,size,mime,parts,has_thumb,device)
  values(p_id,p_room,left(p_name,200),greatest(p_size,0),left(p_mime,100),p_parts,p_thumb,left(p_device,40))
  on conflict (id) do nothing;
end $$;
grant execute on function public.tf_add(text,text,text,bigint,text,int,boolean,text) to anon;
create or replace function public.tf_device_hello(p_room text,p_device text,p_name text,p_state text,p_done int,p_total int)
returns void language plpgsql security definer set search_path=public as $$
begin
  if p_room !~ '^[A-Z2-9]{8}$' or p_device !~ '^[a-f0-9]{8,40}$' then raise exception 'bad'; end if;
  insert into transfer_devices(room,device,name,state,done,total) values(p_room,p_device,left(p_name,60),left(p_state,20),greatest(p_done,0),greatest(p_total,0))
  on conflict (room,device) do update set name=excluded.name,state=excluded.state,done=excluded.done,total=excluded.total,last_seen=now();
end $$;
create or replace function public.tf_devices(p_room text)
returns table(device text,name text,state text,done int,total int,first_seen timestamptz,last_seen timestamptz,files bigint)
language sql security definer set search_path=public as $$
  select d.device,d.name,d.state,d.done,d.total,d.first_seen,d.last_seen,
   (select count(*) from transfer_files f where f.room=d.room and f.device=d.device) from transfer_devices d
  where d.room=p_room and p_room ~ '^[A-Z2-9]{8}$' order by d.first_seen;
$$;
grant execute on function public.tf_device_hello(text,text,text,text,int,int) to anon;
grant execute on function public.tf_devices(text) to anon;
drop function if exists public.tf_list(text);
create or replace function public.tf_list(p_room text)
returns table(id text,name text,size bigint,mime text,parts int,has_thumb boolean,created_at timestamptz,deleted_at timestamptz,device text)
language sql security definer set search_path=public as $$
  select id,name,size,mime,parts,has_thumb,created_at,deleted_at,device from transfer_files
  where room=p_room and p_room ~ '^[A-Z2-9]{8}$' order by created_at desc, name;
$$;
grant execute on function public.tf_list(text) to anon;
