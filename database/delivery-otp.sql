BEGIN;
CREATE TABLE IF NOT EXISTS public.delivery_otps(order_id bigint PRIMARY KEY REFERENCES public.orders(id),code text NOT NULL,attempts integer NOT NULL DEFAULT 0);
ALTER TABLE public.delivery_otps ENABLE ROW LEVEL SECURITY;
REVOKE ALL ON public.delivery_otps FROM anon,authenticated;
CREATE OR REPLACE FUNCTION public.my_delivery_otp(p_id bigint) RETURNS text LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE v text;
BEGIN
IF NOT EXISTS(SELECT 1 FROM public.orders WHERE id=p_id AND customer_id=auth.uid() AND status='picked_up') THEN RAISE EXCEPTION 'OTP unavailable'; END IF;
INSERT INTO public.delivery_otps(order_id,code) VALUES(p_id,lpad(floor(random()*1000000)::integer::text,6,'0')) ON CONFLICT DO NOTHING;
SELECT code INTO v FROM public.delivery_otps WHERE order_id=p_id; RETURN v;
END; $$;
CREATE OR REPLACE FUNCTION public.confirm_delivery_otp(p_id bigint,p_code text) RETURNS boolean LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE v public.delivery_otps%rowtype;
BEGIN
IF NOT EXISTS(SELECT 1 FROM public.orders WHERE id=p_id AND rider_id=auth.uid() AND status='picked_up' FOR UPDATE) THEN RAISE EXCEPTION 'Delivery unavailable'; END IF;
SELECT * INTO v FROM public.delivery_otps WHERE order_id=p_id FOR UPDATE;
IF NOT FOUND OR v.attempts>=5 THEN RETURN false; END IF;
IF v.code IS DISTINCT FROM p_code THEN UPDATE public.delivery_otps SET attempts=attempts+1 WHERE order_id=p_id; RETURN false; END IF;
PERFORM set_config('bwrcart.verified_delivery',p_id::text,true);
UPDATE public.orders SET status='delivered' WHERE id=p_id;
DELETE FROM public.delivery_otps WHERE order_id=p_id;
RETURN true;
END; $$;
CREATE OR REPLACE FUNCTION public.guard_delivery_otp() RETURNS trigger LANGUAGE plpgsql SET search_path='' AS $$
BEGIN
IF NEW.status='delivered' AND OLD.status IS DISTINCT FROM NEW.status AND current_setting('bwrcart.verified_delivery',true) IS DISTINCT FROM NEW.id::text THEN RAISE EXCEPTION 'Delivery OTP required'; END IF;
RETURN NEW;
END; $$;
DROP TRIGGER IF EXISTS guard_delivery_otp ON public.orders;
CREATE TRIGGER guard_delivery_otp BEFORE UPDATE ON public.orders FOR EACH ROW EXECUTE FUNCTION public.guard_delivery_otp();
REVOKE ALL ON FUNCTION public.my_delivery_otp(bigint),public.confirm_delivery_otp(bigint,text) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.my_delivery_otp(bigint),public.confirm_delivery_otp(bigint,text) TO authenticated;
COMMIT;