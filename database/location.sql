begin;
create table public.delivery_boundary(id integer primary key check(id=1), polygon jsonb not null check(jsonb_typeof(polygon)='array' and jsonb_array_length(polygon)>=3));
alter table public.delivery_boundary enable row level security;
revoke all on public.delivery_boundary from anon,authenticated;
alter table public.orders add column delivery_lat double precision, add column delivery_lng double precision;
create function public.in_delivery_area(lat double precision,lng double precision) returns boolean language plpgsql stable security definer set search_path='' as $$
declare p jsonb; n integer; i integer; j integer; a jsonb; b jsonb; inside boolean:=false; ax double precision; ay double precision; bx double precision; b_y double precision;
begin
if lat is null or lng is null or lat not between -90 and 90 or lng not between -180 and 180 then return false; end if;
select polygon into p from public.delivery_boundary where id=1;
if p is null then return false; end if;
n:=jsonb_array_length(p); j:=n-1;
for i in 0..n-1 loop
a:=p->i; b:=p->j; ax:=(a->>0)::double precision; ay:=(a->>1)::double precision; bx:=(b->>0)::double precision; b_y:=(b->>1)::double precision;
if (ay>lat)<>(b_y>lat) then if lng<(bx-ax)*(lat-ay)/(b_y-ay)+ax then inside:=not inside; end if; end if;
j:=i;
end loop; return inside;
end; $$;
revoke all on function public.in_delivery_area(double precision,double precision) from public;
grant execute on function public.in_delivery_area(double precision,double precision) to authenticated,anon;
create function public.place_local_order(p_items jsonb,p_name text,p_phone text,p_address text,p_lat double precision,p_lng double precision) returns bigint language plpgsql security definer set search_path='' as $$
declare v_id bigint;
begin
if not public.in_delivery_area(p_lat,p_lng) then raise exception 'Delivery unavailable at this location'; end if;
v_id:=public.place_order(p_items,p_name,p_phone,p_address);
update public.orders set delivery_lat=p_lat,delivery_lng=p_lng where id=v_id;
return v_id;
end; $$;
revoke all on function public.place_local_order(jsonb,text,text,text,double precision,double precision) from public,anon;
grant execute on function public.place_local_order(jsonb,text,text,text,double precision,double precision) to authenticated;
revoke execute on function public.place_order(jsonb,text,text,text) from authenticated;
commit;
-- Before activation, populate delivery_boundary with verified municipal polygon coordinates [longitude,latitude].
-- Without a boundary, all new orders are rejected. Apply only after frontend and boundary are ready.
