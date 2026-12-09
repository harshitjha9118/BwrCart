BEGIN;
CREATE TABLE IF NOT EXISTS public.coupons(code text PRIMARY KEY CHECK(code ~ '^[A-Z0-9_-]{3,24}$'),kind text NOT NULL CHECK(kind IN ('fixed','percent')),value numeric NOT NULL CHECK(value>0),minimum_order numeric NOT NULL DEFAULT 0 CHECK(minimum_order>=0),expires_at timestamptz NOT NULL,active boolean NOT NULL DEFAULT true,CHECK(kind<>'percent' OR value<=100));
ALTER TABLE public.coupons ENABLE ROW LEVEL SECURITY;
CREATE POLICY coupon_admin ON public.coupons FOR ALL TO authenticated USING(public.is_admin()) WITH CHECK(public.is_admin());
GRANT SELECT,INSERT,UPDATE,DELETE ON public.coupons TO authenticated;
ALTER TABLE public.orders ADD COLUMN IF NOT EXISTS coupon_code text, ADD COLUMN IF NOT EXISTS coupon_discount numeric NOT NULL DEFAULT 0 CHECK(coupon_discount>=0);
CREATE OR REPLACE FUNCTION public.coupon_amount(p_code text,p_subtotal numeric) RETURNS numeric LANGUAGE plpgsql STABLE SECURITY DEFINER SET search_path='' AS $$
DECLARE c public.coupons%rowtype;
BEGIN
SELECT * INTO c FROM public.coupons WHERE code=upper(trim(p_code)) AND active AND expires_at>now();
IF NOT FOUND OR p_subtotal<c.minimum_order THEN RAISE EXCEPTION 'Coupon invalid, expired or minimum order not met'; END IF;
RETURN least(p_subtotal,round(CASE WHEN c.kind='percent' THEN p_subtotal*c.value/100 ELSE c.value END,2));
END; $$;
REVOKE ALL ON FUNCTION public.coupon_amount(text,numeric) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.coupon_amount(text,numeric) TO authenticated;
COMMIT;