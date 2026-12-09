BEGIN;
ALTER TABLE public.orders ADD COLUMN IF NOT EXISTS rider_accepted_at timestamptz;
CREATE TABLE IF NOT EXISTS public.rider_declines(order_id bigint REFERENCES public.orders(id),rider_id uuid REFERENCES auth.users(id),PRIMARY KEY(order_id,rider_id));
ALTER TABLE public.rider_declines ENABLE ROW LEVEL SECURITY;
CREATE OR REPLACE FUNCTION public.auto_assign_order(p_id bigint) RETURNS uuid LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE o public.orders%rowtype; v uuid; x double precision; y double precision;
BEGIN
IF NOT public.is_admin() THEN RAISE EXCEPTION 'Admin required'; END IF;
SELECT * INTO o FROM public.orders WHERE id=p_id FOR UPDATE;
IF NOT FOUND OR o.status<>'ready' THEN RAISE EXCEPTION 'Order not ready'; END IF;
SELECT s.pickup_lat,s.pickup_lng INTO x,y FROM public.products p JOIN public.shops s ON s.id=p.shop_id WHERE p.id=(o.items->0->>'id')::bigint;
IF x IS NULL OR y IS NULL THEN RAISE EXCEPTION 'Shop pickup location missing'; END IF;
SELECT r.rider_id INTO v FROM public.rider_live r JOIN public.profiles p ON p.id=r.rider_id AND p.role='rider' WHERE r.online AND r.updated_at>now()-interval '90 seconds' AND r.lat IS NOT NULL AND r.lng IS NOT NULL AND NOT EXISTS(SELECT 1 FROM public.orders a WHERE a.rider_id=r.rider_id AND a.status IN ('assigned','picked_up')) AND NOT EXISTS(SELECT 1 FROM public.rider_declines d WHERE d.order_id=p_id AND d.rider_id=r.rider_id) ORDER BY power(r.lat-x,2)+power((r.lng-y)*cos(radians(x)),2) LIMIT 1 FOR UPDATE OF r SKIP LOCKED;
IF v IS NULL THEN RAISE EXCEPTION 'No available rider'; END IF;
UPDATE public.orders SET rider_id=v,status='assigned',rider_accepted_at=NULL WHERE id=p_id; RETURN v;
END; $$;
CREATE OR REPLACE FUNCTION public.respond_delivery(p_id bigint,p_accept boolean) RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
IF NOT EXISTS(SELECT 1 FROM public.orders WHERE id=p_id AND rider_id=auth.uid() AND status='assigned' AND rider_accepted_at IS NULL FOR UPDATE) THEN RAISE EXCEPTION 'Assignment unavailable'; END IF;
IF p_accept THEN UPDATE public.orders SET rider_accepted_at=now() WHERE id=p_id;
ELSE INSERT INTO public.rider_declines VALUES(p_id,auth.uid()) ON CONFLICT DO NOTHING; UPDATE public.orders SET status='ready',rider_id=NULL,rider_accepted_at=NULL WHERE id=p_id; END IF;
END; $$;
CREATE OR REPLACE FUNCTION public.guard_pickup() RETURNS trigger LANGUAGE plpgsql SET search_path='' AS $$
BEGIN
IF OLD.status='assigned' AND NEW.status='picked_up' AND OLD.rider_accepted_at IS NULL THEN RAISE EXCEPTION 'Accept delivery first'; END IF;
IF NEW.status='assigned' AND (OLD.status IS DISTINCT FROM NEW.status OR OLD.rider_id IS DISTINCT FROM NEW.rider_id) THEN NEW.rider_accepted_at=NULL; END IF;
RETURN NEW;
END; $$;
DROP TRIGGER IF EXISTS guard_pickup ON public.orders;
CREATE TRIGGER guard_pickup BEFORE UPDATE ON public.orders FOR EACH ROW EXECUTE FUNCTION public.guard_pickup();
REVOKE ALL ON FUNCTION public.auto_assign_order(bigint),public.respond_delivery(bigint,boolean) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.auto_assign_order(bigint),public.respond_delivery(bigint,boolean) TO authenticated;
ALTER TABLE public.shops ADD COLUMN IF NOT EXISTS opening_time time, ADD COLUMN IF NOT EXISTS closing_time time;
COMMIT;