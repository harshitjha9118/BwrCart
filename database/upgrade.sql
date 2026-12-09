begin;
create or replace function public.place_order(p_items jsonb,p_name text,p_phone text,p_address text) returns bigint language plpgsql security definer set search_path='' as $$
declare v_total numeric; v_items jsonb; v_id bigint; v_fee numeric; v_rider numeric;
begin
if auth.uid() is null or not exists(select 1 from public.profiles where id=auth.uid() and role='customer') then raise exception 'Customer login required'; end if;
if jsonb_typeof(p_items) <> 'array' or jsonb_array_length(p_items) not between 1 and 50 or length(trim(p_name)) not between 1 and 100 or length(trim(p_address)) not between 5 and 500 or p_phone !~ '^[0-9]{10}$' then raise exception 'Invalid order'; end if;
if exists(select 1 from jsonb_to_recordset(p_items) as x(id bigint,qty integer) where id is null or qty is null or qty not between 1 and 20) then raise exception 'Invalid quantity'; end if;
select sum(p.price*x.qty),jsonb_agg(jsonb_build_object('id',p.id,'name',p.name,'qty',x.qty,'price',p.price,'shop',s.name,'pickup',s.address)) into v_total,v_items from jsonb_to_recordset(p_items) as x(id bigint,qty integer) join public.products p on p.id=x.id and p.available join public.shops s on s.id=p.shop_id and s.active;
if v_total is null or jsonb_array_length(v_items) <> jsonb_array_length(p_items) then raise exception 'Product unavailable'; end if;
select delivery_fee,rider_fee into v_fee,v_rider from public.settings where id=1;
insert into public.orders(customer_id,customer_name,phone,address,items,subtotal,delivery_fee,rider_fee) values(auth.uid(),p_name,p_phone,p_address,v_items,v_total,v_fee,v_rider) returning id into v_id; return v_id;
end; $$;
create or replace function public.advance_order(p_id bigint,p_status text,p_rider uuid default null) returns void language plpgsql security definer set search_path='' as $$
declare o public.orders%rowtype;
begin
select * into o from public.orders where id=p_id for update;
if not found then raise exception 'Order not found'; end if;
if public.is_admin() then
if p_status='assigned' and o.status='ready' and exists(select 1 from public.profiles where id=p_rider and role='rider') then update public.orders set status=p_status,rider_id=p_rider where id=p_id;
elsif (o.status,p_status) in (('pending','accepted'),('accepted','preparing'),('preparing','ready')) or (p_status='cancelled' and o.status in ('pending','accepted','preparing','ready','assigned')) then update public.orders set status=p_status where id=p_id;
else raise exception 'Invalid transition'; end if;
elsif o.rider_id=auth.uid() and exists(select 1 from public.profiles where id=auth.uid() and role='rider') and (o.status,p_status) in (('assigned','picked_up'),('picked_up','delivered')) then update public.orders set status=p_status where id=p_id;
else raise exception 'Not allowed'; end if;
end; $$;
revoke all on function public.place_order(jsonb,text,text,text),public.advance_order(bigint,text,uuid) from public,anon;
grant execute on function public.place_order(jsonb,text,text,text),public.advance_order(bigint,text,uuid) to authenticated;
commit;