BEGIN;
CREATE TABLE IF NOT EXISTS public.rider_settlements(id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,rider_id uuid NOT NULL REFERENCES auth.users(id),amount numeric NOT NULL CHECK(amount>0),reference text NOT NULL,created_at timestamptz NOT NULL DEFAULT now());
ALTER TABLE public.rider_settlements ENABLE ROW LEVEL SECURITY;
CREATE POLICY settlement_read ON public.rider_settlements FOR SELECT TO authenticated USING(rider_id=auth.uid() OR public.is_admin());
GRANT SELECT ON public.rider_settlements TO authenticated;
CREATE OR REPLACE FUNCTION public.record_rider_settlement(p_rider uuid,p_amount numeric,p_reference text) RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE balance numeric;
BEGIN
IF NOT public.is_admin() THEN RAISE EXCEPTION 'Admin required'; END IF;
PERFORM 1 FROM public.profiles WHERE id=p_rider AND role='rider' FOR UPDATE;
IF NOT FOUND THEN RAISE EXCEPTION 'Invalid rider'; END IF;
SELECT coalesce(sum(rider_fee),0)-(SELECT coalesce(sum(amount),0) FROM public.rider_settlements WHERE rider_id=p_rider) INTO balance FROM public.orders WHERE rider_id=p_rider AND status='delivered';
IF p_amount IS NULL OR p_amount<=0 OR p_amount>balance OR nullif(trim(p_reference),'') IS NULL THEN RAISE EXCEPTION 'Invalid settlement'; END IF;
INSERT INTO public.rider_settlements(rider_id,amount,reference) VALUES(p_rider,p_amount,trim(p_reference));
END; $$;
REVOKE ALL ON FUNCTION public.record_rider_settlement(uuid,numeric,text) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.record_rider_settlement(uuid,numeric,text) TO authenticated;
COMMIT;