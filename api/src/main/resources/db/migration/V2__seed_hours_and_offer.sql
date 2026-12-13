-- Opening hours from requirements 2.2 (staff can change them later).
insert into opening_hours (day_of_week, opens, closes, last_orders_mins) values
    (0, '17:00', '22:00', 30),  -- Sunday
    (1, '17:30', '22:30', 30),
    (2, '17:30', '22:30', 30),
    (3, '17:30', '22:30', 30),
    (4, '17:30', '22:30', 30),
    (5, '17:00', '23:00', 30),
    (6, '17:00', '23:00', 30);  -- Saturday

-- The everyday offer shown on the website.
insert into offer (badge, title, body, style, sort_order) values
    ('Every day', '10% off every collection order',
     'Order for collection and 10% comes off your bill. No code needed.', 'accent', 0);
