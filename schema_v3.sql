alter table public.transfer_devices add column if not exists display_name text;
create or replace function public.tf_device_rename(p_room text,p_device text,p_name text) returns void
language sql security definer set search_path=public as $$
  update transfer_devices set display_name=nullif(left(trim(p_name),60),'') where room=p_room and device=p_device and p_room ~ '^[A-Z2-9]{8}$';
$$;
grant execute on function public.tf_device_rename(text,text,text) to anon;
drop function if exists public.tf_devices(text);
create or replace function public.tf_devices(p_room text)
returns table(device text,name text,state text,done int,total int,first_seen timestamptz,last_seen timestamptz,files bigint)
language sql security definer set search_path=public as $$
  select d.device,coalesce(d.display_name,d.name),d.state,d.done,d.total,d.first_seen,d.last_seen,
   (select count(*) from transfer_files f where f.room=d.room and f.device=d.device) from transfer_devices d
  where d.room=p_room and p_room ~ '^[A-Z2-9]{8}$' order by d.first_seen;
$$;
grant execute on function public.tf_devices(text) to anon;
