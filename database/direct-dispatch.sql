BEGIN;
CREATE OR REPLACE FUNCTION public.available_delivery_offers()
RETURNS TABLE(id bigint,total numeric,rider_fee numeric,shops jsonb)
LANGUAGE sql SECURITY DEFINER SET search_path='' AS $$
SELECT o.id,o.total::numeric,o.rider_fee::numeric,
COALESCE((SELECT jsonb_agg(DISTINCT i->>'shop') FROM jsonb_array_elements(o.items) i),'[]'::jsonb)
FROM public.orders o
WHERE o.status IN ('pending','accepted','preparing','ready') AND o.rider_id IS NULL
AND EXISTS(SELECT 1 FROM public.profiles p JOIN public.rider_live r ON r.rider_id=p.id WHERE p.id=auth.uid() AND p.role='rider' AND r.online AND r.updated_at>now()-interval '90 seconds')
AND NOT EXISTS(SELECT 1 FROM public.orders a WHERE a.rider_id=auth.uid() AND a.status IN ('assigned','picked_up'))
AND NOT EXISTS(SELECT 1 FROM public.rider_declines d WHERE d.order_id=o.id AND d.rider_id=auth.uid())
ORDER BY o.id LIMIT 50;
$$;
CREATE OR REPLACE FUNCTION public.claim_delivery_offer(p_id bigint,p_accept boolean)
RETURNS void LANGUAGE plpgsql SECURITY DEFINER SET search_path='' AS $$
BEGIN
PERFORM 1 FROM public.rider_live r JOIN public.profiles p ON p.id=r.rider_id WHERE r.rider_id=auth.uid() AND p.role='rider' AND r.online AND r.updated_at>now()-interval '90 seconds' FOR UPDATE OF r;
IF NOT FOUND THEN RAISE EXCEPTION 'Go online first'; END IF;
PERFORM 1 FROM public.orders WHERE id=p_id AND status IN ('pending','accepted','preparing','ready') AND rider_id IS NULL FOR UPDATE;
IF NOT FOUND THEN RAISE EXCEPTION 'Order already taken or unavailable'; END IF;
IF p_accept THEN
IF EXISTS(SELECT 1 FROM public.orders WHERE rider_id=auth.uid() AND status IN ('assigned','picked_up')) THEN RAISE EXCEPTION 'Complete active delivery first'; END IF;
IF EXISTS(SELECT 1 FROM public.rider_declines WHERE order_id=p_id AND rider_id=auth.uid()) THEN RAISE EXCEPTION 'Offer declined'; END IF;
UPDATE public.orders SET status='assigned',rider_id=auth.uid(),rider_accepted_at=NULL WHERE id=p_id;
UPDATE public.orders SET rider_accepted_at=now() WHERE id=p_id;
ELSE
INSERT INTO public.rider_declines(order_id,rider_id) VALUES(p_id,auth.uid()) ON CONFLICT DO NOTHING;
END IF;
END; $$;
REVOKE ALL ON FUNCTION public.available_delivery_offers(),public.claim_delivery_offer(bigint,boolean) FROM PUBLIC,anon;
GRANT EXECUTE ON FUNCTION public.available_delivery_offers(),public.claim_delivery_offer(bigint,boolean) TO authenticated;
COMMIT;