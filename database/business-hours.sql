BEGIN;
ALTER TABLE public.settings ADD COLUMN IF NOT EXISTS accepting_orders boolean NOT NULL DEFAULT true;
CREATE OR REPLACE FUNCTION public.guard_business_hours() RETURNS trigger LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
IF NOT EXISTS(SELECT 1 FROM public.settings WHERE id=1 AND accepting_orders) OR (clock_timestamp() AT TIME ZONE 'Asia/Kolkata')::time < time '06:00' OR (clock_timestamp() AT TIME ZONE 'Asia/Kolkata')::time >= time '22:00' THEN RAISE EXCEPTION 'BwrCart is closed. Delivery hours: 6 AM to 10 PM'; END IF;
RETURN NEW;
END; $$;
DROP TRIGGER IF EXISTS guard_business_hours ON public.orders;
CREATE TRIGGER guard_business_hours BEFORE INSERT ON public.orders FOR EACH ROW EXECUTE FUNCTION public.guard_business_hours();
COMMIT;