BEGIN;
CREATE OR REPLACE FUNCTION public.cancel_customer_order(p_id bigint) RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
UPDATE public.orders SET status='cancelled' WHERE id=p_id AND customer_id=auth.uid() AND status IN ('pending','accepted','preparing','ready','assigned') AND created_at > clock_timestamp()-interval '60 seconds';
IF NOT FOUND THEN RAISE EXCEPTION 'Cancellation window closed or order unavailable'; END IF;
END; $$;
REVOKE ALL ON FUNCTION public.cancel_customer_order(bigint) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.cancel_customer_order(bigint) TO authenticated;
CREATE TABLE IF NOT EXISTS public.order_reviews(order_id bigint PRIMARY KEY REFERENCES public.orders(id), customer_id uuid NOT NULL REFERENCES auth.users(id), rating integer NOT NULL CHECK(rating BETWEEN 1 AND 5), review text NOT NULL DEFAULT '' CHECK(char_length(review)<=500), created_at timestamptz DEFAULT now());
ALTER TABLE public.order_reviews ENABLE ROW LEVEL SECURITY;
CREATE POLICY review_read ON public.order_reviews FOR SELECT TO authenticated USING(customer_id=auth.uid() OR public.is_admin());
GRANT SELECT ON public.order_reviews TO authenticated;
CREATE OR REPLACE FUNCTION public.review_order(p_id bigint,p_rating integer,p_review text) RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
IF NOT EXISTS(SELECT 1 FROM public.orders WHERE id=p_id AND customer_id=auth.uid() AND status='delivered') THEN RAISE EXCEPTION 'Delivered order required'; END IF;
INSERT INTO public.order_reviews(order_id,customer_id,rating,review) VALUES(p_id,auth.uid(),p_rating,coalesce(p_review,'')) ON CONFLICT(order_id) DO UPDATE SET rating=excluded.rating,review=excluded.review;
END; $$;
REVOKE ALL ON FUNCTION public.review_order(bigint,integer,text) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.review_order(bigint,integer,text) TO authenticated;
CREATE OR REPLACE FUNCTION public.track_my_rider(p_id bigint) RETURNS TABLE(lat double precision,lng double precision,updated_at timestamptz) LANGUAGE sql STABLE SECURITY DEFINER SET search_path='' AS $$
SELECT r.lat,r.lng,r.updated_at FROM public.orders o JOIN public.rider_live r ON r.rider_id=o.rider_id WHERE o.id=p_id AND o.customer_id=auth.uid() AND o.status='picked_up' AND r.online AND r.updated_at>now()-interval '90 seconds';
$$;
REVOKE ALL ON FUNCTION public.track_my_rider(bigint) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.track_my_rider(bigint) TO authenticated;
COMMIT;