CREATE TABLE IF NOT EXISTS public.cod_deposits(id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,rider_id uuid NOT NULL REFERENCES public.profiles(id),amount numeric(12,2) NOT NULL CHECK(amount>0),reference text,created_at timestamptz NOT NULL DEFAULT now());
ALTER TABLE public.cod_deposits ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS cod_read ON public.cod_deposits;
CREATE POLICY cod_read ON public.cod_deposits FOR SELECT TO authenticated USING(rider_id=auth.uid() OR public.is_admin());
GRANT SELECT ON public.cod_deposits TO authenticated;
CREATE OR REPLACE FUNCTION public.record_cod_deposit(p_rider uuid,p_amount numeric,p_reference text) RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
DECLARE due numeric;
BEGIN
IF NOT public.is_admin() THEN RAISE EXCEPTION 'Admin required'; END IF;
PERFORM 1 FROM public.profiles WHERE id=p_rider FOR UPDATE;
SELECT COALESCE(sum(total),0) INTO due FROM public.orders WHERE rider_id=p_rider AND status='delivered' AND upper(payment_method)='COD';
due:=due-(SELECT COALESCE(sum(amount),0) FROM public.cod_deposits WHERE rider_id=p_rider);
IF p_amount IS NULL OR p_amount<=0 OR p_amount>due THEN RAISE EXCEPTION 'Invalid deposit amount'; END IF;
INSERT INTO public.cod_deposits(rider_id,amount,reference) VALUES(p_rider,p_amount,p_reference);
END; $$;
REVOKE ALL ON FUNCTION public.record_cod_deposit(uuid,numeric,text) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.record_cod_deposit(uuid,numeric,text) TO authenticated;