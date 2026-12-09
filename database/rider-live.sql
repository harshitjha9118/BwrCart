create table if not exists public.rider_live (rider_id uuid primary key references public.profiles(id) on delete cascade, online boolean not null default false, lat double precision, lng double precision, updated_at timestamptz not null default now());
alter table public.rider_live enable row level security;
create policy rider_live_read on public.rider_live for select to authenticated using (rider_id=auth.uid() or public.is_admin());
grant select on public.rider_live to authenticated;
create or replace function public.report_rider(p_online boolean,p_lat double precision,p_lng double precision) returns void language plpgsql security definer set search_path='' as $$
begin
if not exists(select 1 from public.profiles where id=auth.uid() and role='rider') then raise exception 'Rider required'; end if;
if p_online and (p_lat is null or p_lng is null or p_lat not between -90 and 90 or p_lng not between -180 and 180) then raise exception 'Invalid GPS'; end if;
insert into public.rider_live values(auth.uid(),p_online,case when p_online then p_lat end,case when p_online then p_lng end,now()) on conflict(rider_id) do update set online=excluded.online,lat=excluded.lat,lng=excluded.lng,updated_at=excluded.updated_at;
end; $$;
revoke all on function public.report_rider(boolean,double precision,double precision) from public,anon;
grant execute on function public.report_rider(boolean,double precision,double precision) to authenticated;