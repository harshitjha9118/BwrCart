create or replace function public.save_delivery_boundary(p_polygon jsonb) returns void language plpgsql security definer set search_path='' as $$
begin
if not public.is_admin() then raise exception 'Admin required'; end if;
if jsonb_typeof(p_polygon) is distinct from 'array' or jsonb_array_length(p_polygon) not between 3 and 500 then raise exception 'Invalid polygon'; end if;
insert into public.delivery_boundary(id,polygon) values(1,p_polygon) on conflict(id) do update set polygon=excluded.polygon;
end; $$;
revoke all on function public.save_delivery_boundary(jsonb) from public,anon;
grant execute on function public.save_delivery_boundary(jsonb) to authenticated;
create policy boundary_admin_read on public.delivery_boundary for select to authenticated using(public.is_admin());
grant select on public.delivery_boundary to authenticated;