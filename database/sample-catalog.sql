-- Sample catalog only; unavailable until merchant verification.
INSERT INTO public.products(shop_id,name,category,description,price,available)
SELECT s.id,v.name,s.category,v.description,v.price,false
FROM public.shops s
JOIN (VALUES
('sweets','Gulab Jamun (250 g)','Sample listing',100),
('sweets','Rasgulla (250 g)','Sample listing',100),
('sweets','Besan Laddu (250 g)','Sample listing',120),
('sweets','Samosa (1 pc)','Sample listing',15),
('grocery','Atta (5 kg)','Sample listing',230),
('grocery','Rice (1 kg)','Sample listing',65),
('grocery','Sugar (1 kg)','Sample listing',48),
('grocery','Toor Dal (1 kg)','Sample listing',150),
('grocery','Salt (1 kg)','Sample listing',25),
('food','Veg Biryani','Sample listing',100),
('food','Paneer Curry','Sample listing',150),
('food','Tandoori Roti','Sample listing',15)
) AS v(category,name,description,price) ON s.category=v.category
WHERE s.name IN ('Pandey Misthan Bhandar','Pratham Raja Sweet House','Garv Misthan Bhandar','Chaurasiya General Store','Mahakal General Store','Anshu General Store','Om Shiv Shakti General Store','The Shahi Biryani','New Bundelkhand Dhaba')
AND NOT EXISTS(SELECT 1 FROM public.products p WHERE p.shop_id=s.id AND p.name=v.name);
INSERT INTO public.products(shop_id,name,category,description,price,available)
SELECT s.id,v.name,'food','Sample listing',v.price,false
FROM public.shops s CROSS JOIN (VALUES ('Chocolate Cake (500 g)',350),('Vanilla Cake (500 g)',300),('Chocolate Pastry',60)) v(name,price)
WHERE s.name='Kavya Cakes' AND NOT EXISTS(SELECT 1 FROM public.products p WHERE p.shop_id=s.id AND p.name=v.name);