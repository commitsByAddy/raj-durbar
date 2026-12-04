-- Menu from the website design (web/src/data/menu.json): 11 sections, 119 dishes.
-- Generated; staff manage the menu after this.

insert into menu_section (slug, name, short_label, blurb, price_strip, sort_order) values ('veg-starters', 'Vegetarian Starters', 'Veg starters', null, null, 0);
insert into menu_item (section_id, name, description, price, spice, chefs_pick, allergens, sort_order)
select id, v.* from menu_section, (values
    ('Papadoms', 'Plain or spicy.', 1.00::numeric, null, false, 'Ask staff about allergens', 0),
    ('Vegetable Pakoda', 'Fritters of chopped onion, potato and cauliflower in a gram flour batter.', 4.25::numeric, null, false, 'Ask staff about allergens', 1),
    ('Vegetable Samosa', 'Fried pastry parcels filled with potatoes and vegetables.', 4.95::numeric, null, false, 'Contains: gluten', 2),
    ('Vegetable Momo', 'Nepalese steamed dumplings with a spicy, tangy tomato and sesame chutney.', 5.50::numeric, null, false, 'Contains: gluten, sesame', 3),
    ('Chilli Paneer', 'Spicy, tangy paneer with peppers, onions and a blend of soy sauce, garlic and chilli.', 5.95::numeric, 'Medium', false, 'Contains: dairy, soya', 4),
    ('Paneer Tikka', 'Soft paneer cubes marinated in aromatic spices and grilled.', 5.95::numeric, null, false, 'Contains: dairy', 5),
    ('Chilli Mogo', 'Crispy fried cassava with peppers, onions and a blend of soy sauce, garlic and chilli.', 5.50::numeric, 'Medium', false, 'Contains: dairy, soya', 6),
    ('Onion Bhaji', 'Onion slices in gram flour batter, fried until crisp.', 4.75::numeric, null, false, 'Contains: eggs', 7),
    ('Mixed Vegetable Platter', 'An assortment of vegetarian starters, ideal for two people.', 8.95::numeric, null, false, 'Contains: gluten, dairy, eggs', 8)
) as v(name, description, price, spice, chefs_pick, allergens, sort_order)
where slug = 'veg-starters';

insert into menu_section (slug, name, short_label, blurb, price_strip, sort_order) values ('nonveg-starters', 'Non-Veg Starters', 'Non-veg starters', null, null, 1);
insert into menu_item (section_id, name, description, price, spice, chefs_pick, allergens, sort_order)
select id, v.* from menu_section, (values
    ('Chicken Tikka / Lamb Tikka', 'Chicken or lamb cubes marinated in spices and roasted in the tandoor. (+55p for lamb)', 5.50::numeric, null, false, 'Contains: dairy', 0),
    ('Sadheko Chicken', 'Tender chicken pieces tossed with Nepalese spices, garlic, ginger, spring onions and lemon juice.', 5.95::numeric, null, false, 'Contains: dairy, mustard', 1),
    ('Chicken Pakoda', 'Crispy chicken pieces coated in spiced gram flour and deep-fried. Served with mint chutney.', 5.95::numeric, null, false, 'Ask staff about allergens', 2),
    ('Seekh Kebab', 'Tender rolls of minced meat with garlic, ginger, coriander and spices.', 6.25::numeric, null, false, 'Ask staff about allergens', 3),
    ('Lamb Samosa', 'Crispy fried pastry filled with minced meat.', 5.50::numeric, null, false, 'Contains: gluten', 4),
    ('Chicken / Lamb Momo', 'Nepali steamed dumplings with a spicy, tangy tomato and sesame chutney.', 6.95::numeric, null, true, 'Contains: gluten, sesame', 5),
    ('Chicken Chilli', 'Spicy, tangy chicken with peppers, onions and a blend of soy sauce, garlic and chilli.', 6.50::numeric, 'Medium', false, 'Contains: gluten, soya', 6),
    ('Chicken Chaat Puri', 'Tangy chicken pieces tossed in chaat masala, fresh herbs and onions.', 6.25::numeric, null, false, 'Contains: dairy, gluten', 7),
    ('Fish Pakoda', 'Marinated fish, battered and deep-fried.', 6.50::numeric, null, false, 'Contains: fish', 8),
    ('Chilli Squid', 'Squid tossed in a spicy, tangy sauce with soy sauce, garlic and chilli.', 6.50::numeric, 'Medium', false, 'Contains: molluscs, soya', 9),
    ('Lamb Choila', 'Lamb marinated in Nepali spices with garlic, chilli and fenugreek.', 6.25::numeric, 'Medium', false, 'Contains: dairy', 10),
    ('Salmon Tikka', 'Salmon marinated in yoghurt, lemon and Indian spices, then grilled.', 7.95::numeric, 'Medium', false, 'Contains: dairy, fish', 11),
    ('Prawn Puri', 'Prawns cooked with tomatoes and onions, served with deep-fried bread.', 6.50::numeric, null, false, 'Contains: gluten, fish', 12),
    ('King Prawn Butterfly', 'Marinated in mint and fried in breadcrumbs.', 6.50::numeric, null, false, 'Contains: crustaceans, gluten, eggs', 13),
    ('Tandoori King Prawn', 'Jumbo king prawns marinated in yoghurt and spices, grilled in the clay oven.', 6.50::numeric, null, false, 'Contains: dairy, crustaceans', 14),
    ('Tandoori Platter', 'A combination of kebabs and tikkas, ideal for two people.', 11.95::numeric, null, false, 'Contains: dairy, crustaceans', 15)
) as v(name, description, price, spice, chefs_pick, allergens, sort_order)
where slug = 'nonveg-starters';

insert into menu_section (slug, name, short_label, blurb, price_strip, sort_order) values ('sizzlers', 'Tandoori Sizzlers', 'Tandoori sizzlers', null, null, 2);
insert into menu_item (section_id, name, description, price, spice, chefs_pick, allergens, sort_order)
select id, v.* from menu_section, (values
    ('Tandoori Mix Grill', 'Prawns, chicken tikka, lamb tikka, seekh kebab and tandoori chicken.', 13.95::numeric, null, false, 'Contains: dairy, crustaceans', 0),
    ('Chicken / Lamb Tikka', 'Chicken or lamb cubes marinated in spices and roasted in the clay oven. (+£1 for lamb)', 10.50::numeric, null, false, 'Contains: dairy', 1),
    ('Tandoori Chicken (half)', 'Chicken marinated in yoghurt, garlic, ginger and spices, roasted in the clay oven.', 9.95::numeric, null, false, 'Contains: dairy', 2),
    ('Tandoori King Prawn', 'Marinated jumbo king prawns, cooked in the clay oven.', 13.95::numeric, null, false, 'Contains: dairy, crustaceans', 3),
    ('Chicken / Lamb Shashlik', 'Marinated chicken or lamb skewered with peppers and onion, grilled in the clay oven. (+£1 for lamb)', 10.95::numeric, null, false, 'Contains: dairy', 4),
    ('Tandoori Fish Tikka', 'Fish marinated in garlic, ginger, spices and chilli, roasted in the clay oven.', 11.95::numeric, null, false, 'Contains: dairy, fish', 5),
    ('Paneer Shashlik', 'Marinated paneer grilled with onions and peppers in the clay oven.', 9.95::numeric, null, false, 'Contains: dairy', 6)
) as v(name, description, price, spice, chefs_pick, allergens, sort_order)
where slug = 'sizzlers';

insert into menu_section (slug, name, short_label, blurb, price_strip, sort_order) values ('specials', 'Raj Durbar Specials', 'Raj Durbar specials', null, null, 3);
insert into menu_item (section_id, name, description, price, spice, chefs_pick, allergens, sort_order)
select id, v.* from menu_section, (values
    ('Durbar Chicken', 'Chef''s special Nepalese chicken curry.', 11.50::numeric, 'Medium', true, 'Contains: dairy', 0),
    ('Chicken Chettinad', 'South Indian curry with aromatic spices and coconut.', 11.50::numeric, 'Hot', false, 'Contains: nuts, dairy, mustard', 1),
    ('Butter Chicken', 'Tender chicken in a smooth, creamy tomato sauce with butter, spices and a touch of cream.', 11.50::numeric, null, false, 'Contains: nuts, dairy', 2),
    ('Nepali Chicken Rum Rum', 'A bold, aromatic chicken curry with the fiery spirit of the Himalayas and a kick of Sichuan pepper.', 11.50::numeric, 'Hot', true, 'Ask staff about allergens', 3),
    ('Chicken Haseena', 'Tender chicken in a rich, creamy tomato and cashew gravy, delicately spiced with sweet golden raisins.', 11.50::numeric, null, false, 'Contains: nuts, dairy', 4),
    ('Tawa Gosht', 'Chicken or lamb cooked in the chef''s special spices. (+£1 for lamb)', 11.50::numeric, 'Hot', false, 'Contains: nuts', 5),
    ('Rara Gosht Punjabi', 'A Punjabi dish of tender lamb pieces and minced lamb in an onion and tomato gravy.', 11.95::numeric, 'Medium', false, 'Ask staff about allergens', 6),
    ('Keema Matar', 'Minced lamb cooked with green peas, onions and tomatoes.', 10.95::numeric, 'Medium', false, 'Ask staff about allergens', 7),
    ('Lekali Lamb', 'Flavourful Nepalese lamb curry cooked with courgette.', 11.95::numeric, 'Medium', true, 'Ask staff about allergens', 8),
    ('Aachari Chicken', 'Chicken cooked with mixed pickle in a thick sauce.', 10.95::numeric, null, false, 'Contains: mustard', 9),
    ('Fish Tikka Masala', 'Grilled fish simmered in a rich, creamy tomato sauce with aromatic spices.', 11.95::numeric, null, false, 'Contains: nuts, dairy, fish', 10),
    ('Fish Takatak', 'Fish cooked with onions, fresh tomatoes, garlic and ginger in a spicy sauce.', 11.95::numeric, 'Hot', false, 'Contains: fish', 11),
    ('Paneer Tikka Masala', 'Paneer tikka simmered in a rich, creamy tomato sauce with aromatic spices.', 9.95::numeric, null, false, 'Contains: nuts, dairy', 12),
    ('Kadhai Paneer', 'A North Indian dish of paneer, peppers, onions, tomatoes and spices.', 9.95::numeric, 'Medium', false, 'Contains: dairy', 13),
    ('Nawabi Chicken / Lamb', 'A royal dish of tender chicken or lamb cooked in an aromatic sauce with yoghurt, nuts and spices. (+£1 for lamb)', 11.95::numeric, 'Hot', false, 'Contains: nuts, dairy', 14),
    ('Chicken Rajilla', 'Tender chicken pieces cooked with minced lamb in a rich, aromatic gravy.', 11.50::numeric, 'Medium', false, 'Ask staff about allergens', 15),
    ('Khosa Masu', 'Slow-cooked lamb with caramelised onions and ginger.', 12.95::numeric, 'Medium', false, 'Contains: dairy', 16),
    ('Mis Mas Masu', 'Lamb, chicken and king prawns grilled in the clay oven and cooked in the chef''s special sauce.', 12.95::numeric, 'Medium', false, 'Contains: dairy, crustaceans', 17),
    ('Chicken Roshani', 'Chicken cooked in tomato sauce with onions and fried garlic.', 10.95::numeric, 'Medium', false, 'Ask staff about allergens', 18),
    ('Naga Chicken / Lamb', 'A spicy curry with fiery naga chillies, tomatoes and aromatic spices. (+£1 for lamb)', 11.50::numeric, 'Hot', false, 'Contains: nuts', 19),
    ('Garlic Chicken Chilli Masala', 'Spicy chicken in a masala gravy with garlic and chilli.', 11.95::numeric, 'Hot', false, 'Contains: nuts', 20),
    ('King Prawn Sueraj', 'Succulent king prawns cooked with fresh tomatoes and peppers.', 13.95::numeric, 'Hot', false, 'Ask staff about allergens', 21),
    ('Durbar King Prawn', 'King prawns cooked in the chef''s special Nepali sauce.', 13.95::numeric, 'Medium', false, 'Ask staff about allergens', 22),
    ('Tawa King Prawn', 'Curried king prawns with onions and peppers, served on a tawa.', 13.95::numeric, 'Hot', false, 'Ask staff about allergens', 23)
) as v(name, description, price, spice, chefs_pick, allergens, sort_order)
where slug = 'specials';

insert into menu_section (slug, name, short_label, blurb, price_strip, sort_order) values ('children', 'Children''s Menu', 'Children''s', null, null, 4);
insert into menu_item (section_id, name, description, price, spice, chefs_pick, allergens, sort_order)
select id, v.* from menu_section, (values
    ('Chicken Nuggets and Chips', null, 5.95::numeric, null, false, 'Ask staff about allergens', 0),
    ('Chips', null, 3.50::numeric, null, false, 'Ask staff about allergens', 1)
) as v(name, description, price, spice, chefs_pick, allergens, sort_order)
where slug = 'children';

insert into menu_section (slug, name, short_label, blurb, price_strip, sort_order) values ('classics', 'Indian Classics', 'Indian classics', 'Choose vegetarian, chicken, lamb or king prawn', 'Vegetarian £8.95 · Chicken £10.95 · Lamb £11.95 · King Prawn £13.95', 5);
insert into menu_item (section_id, name, description, price, spice, chefs_pick, allergens, sort_order)
select id, v.* from menu_section, (values
    ('Korma', 'A creamy, nutty curry cooked with spices and cashews.', null::numeric, null, false, 'Contains: nuts, dairy', 0),
    ('Saag', 'A flavourful curry with fresh spinach and garlic.', null::numeric, null, false, 'Contains: dairy', 1),
    ('Curry', 'A classic dish cooked in curry sauce.', null::numeric, null, false, 'Ask staff about allergens', 2),
    ('Madras', 'Rich and tangy, with aromatic spices, tomatoes and chilli.', null::numeric, 'Hot', false, 'Ask staff about allergens', 3),
    ('Vindaloo', 'A sharp, fiery curry made with vinegar, garlic and chillies.', null::numeric, 'Very hot', false, 'Ask staff about allergens', 4),
    ('Dupiaza', 'Cooked with onions and tomatoes for a rich taste.', null::numeric, 'Medium', false, 'Ask staff about allergens', 5),
    ('Dansak', 'A sweet and sour Parsi curry cooked with lentils.', null::numeric, 'Medium', false, 'Ask staff about allergens', 6),
    ('Pathia', 'A hot, sweet and sour curry made with chillies and tamarind.', null::numeric, 'Medium', false, 'Ask staff about allergens', 7),
    ('Rogan Josh', 'An aromatic Kashmiri curry with Kashmiri chilli and tomatoes.', null::numeric, 'Medium', false, 'Ask staff about allergens', 8),
    ('Bhuna', 'A thick curry of sautéed onions, garlic, ginger and spices.', null::numeric, 'Medium', false, 'Ask staff about allergens', 9),
    ('Balti', 'A savoury tomato-based curry with vegetables and aromatic herbs.', null::numeric, 'Medium', false, 'Ask staff about allergens', 10),
    ('Pasanda', 'Tender meat in a creamy spiced yoghurt and nut sauce.', null::numeric, null, false, 'Contains: nuts, dairy', 11),
    ('Kadhai', 'A spicy curry with peppers, tomatoes and a blend of aromatic spices.', null::numeric, 'Medium', false, 'Ask staff about allergens', 12),
    ('Tikka Masala', 'Marinated grilled meat simmered in a creamy tomato sauce.', null::numeric, null, false, 'Contains: nuts, dairy', 13),
    ('Jalfrezi', 'Stir-fried with peppers, onions and tomatoes in a spicy, tangy sauce.', null::numeric, 'Hot', false, 'Ask staff about allergens', 14)
) as v(name, description, price, spice, chefs_pick, allergens, sort_order)
where slug = 'classics';

insert into menu_section (slug, name, short_label, blurb, price_strip, sort_order) values ('biryani', 'Biryani', 'Biryani', 'Aromatic spiced rice served with biryani sauce', null, 6);
insert into menu_item (section_id, name, description, price, spice, chefs_pick, allergens, sort_order)
select id, v.* from menu_section, (values
    ('Chicken Biryani', null, 11.95::numeric, null, false, 'Ask staff about allergens', 0),
    ('Lamb Biryani', null, 12.95::numeric, null, false, 'Ask staff about allergens', 1),
    ('King Prawn Biryani', null, 13.95::numeric, null, false, 'Ask staff about allergens', 2),
    ('Vegetable Biryani', null, 9.95::numeric, null, false, 'Ask staff about allergens', 3),
    ('Chef''s Special Biryani', 'Chicken, lamb and vegetable.', 13.50::numeric, null, false, 'Ask staff about allergens', 4)
) as v(name, description, price, spice, chefs_pick, allergens, sort_order)
where slug = 'biryani';

insert into menu_section (slug, name, short_label, blurb, price_strip, sort_order) values ('sides', 'Side Dishes', 'Side dishes', null, null, 7);
insert into menu_item (section_id, name, description, price, spice, chefs_pick, allergens, sort_order)
select id, v.* from menu_section, (values
    ('Daal Makhani', 'Creamy lentils.', 6.95::numeric, null, false, 'Contains: dairy', 0),
    ('Palak Paneer', 'Spinach and cheese.', 6.50::numeric, null, false, 'Contains: dairy', 1),
    ('Matar Paneer', 'Green peas and cheese.', 6.50::numeric, null, false, 'Contains: dairy', 2),
    ('Aloo Gobi', 'Potatoes and cauliflower.', 5.95::numeric, null, false, 'Ask staff about allergens', 3),
    ('Baingan Bhaji', 'Eggplant curry.', 5.95::numeric, null, false, 'Ask staff about allergens', 4),
    ('Mushroom Bhaji', 'Mushrooms in a thick sauce.', 5.95::numeric, null, false, 'Ask staff about allergens', 5),
    ('Bombay Potato', 'Sautéed potatoes.', 5.95::numeric, null, false, 'Ask staff about allergens', 6),
    ('Bhindi Masala', 'Okra.', 5.95::numeric, null, false, 'Ask staff about allergens', 7),
    ('Tarka Daal', 'Yellow lentils.', 5.95::numeric, null, false, 'Ask staff about allergens', 8),
    ('Saag Aloo', 'Spinach and potatoes.', 5.95::numeric, null, false, 'Ask staff about allergens', 9),
    ('Saag Bhaji', 'Sautéed fresh spinach.', 5.95::numeric, null, false, 'Ask staff about allergens', 10),
    ('Chana Masala', 'Chickpea curry.', 5.95::numeric, null, false, 'Ask staff about allergens', 11),
    ('Chana Paneer', 'Chickpeas and cheese.', 6.50::numeric, null, false, 'Contains: dairy', 12),
    ('Mixed Vegetables', null, 5.95::numeric, null, false, 'Ask staff about allergens', 13)
) as v(name, description, price, spice, chefs_pick, allergens, sort_order)
where slug = 'sides';

insert into menu_section (slug, name, short_label, blurb, price_strip, sort_order) values ('rice', 'Rice', 'Rice', null, null, 8);
insert into menu_item (section_id, name, description, price, spice, chefs_pick, allergens, sort_order)
select id, v.* from menu_section, (values
    ('Steamed Basmati Rice', null, 2.95::numeric, null, false, 'Ask staff about allergens', 0),
    ('Pilau Rice', null, 3.50::numeric, null, false, 'Ask staff about allergens', 1),
    ('Garlic Rice', null, 3.50::numeric, null, false, 'Ask staff about allergens', 2),
    ('Coconut Rice', null, 3.50::numeric, null, false, 'Ask staff about allergens', 3),
    ('Mushroom Rice', null, 3.95::numeric, null, false, 'Ask staff about allergens', 4),
    ('Keema Rice', 'Minced lamb.', 3.95::numeric, null, false, 'Ask staff about allergens', 5),
    ('Jeera Rice', 'Cumin seeds.', 3.50::numeric, null, false, 'Ask staff about allergens', 6),
    ('Matar Rice', 'Green peas.', 3.50::numeric, null, false, 'Ask staff about allergens', 7),
    ('Egg Fried Rice', null, 3.95::numeric, null, false, 'Ask staff about allergens', 8),
    ('Special Fried Rice', 'Egg and peas.', 3.95::numeric, null, false, 'Contains: nuts', 9),
    ('Vegetable Fried Rice', null, 3.50::numeric, null, false, 'Ask staff about allergens', 10)
) as v(name, description, price, spice, chefs_pick, allergens, sort_order)
where slug = 'rice';

insert into menu_section (slug, name, short_label, blurb, price_strip, sort_order) values ('breads', 'Naan & Breads', 'Naan & breads', null, null, 9);
insert into menu_item (section_id, name, description, price, spice, chefs_pick, allergens, sort_order)
select id, v.* from menu_section, (values
    ('Plain Naan', null, 3.25::numeric, null, false, 'Contains: gluten', 0),
    ('Peshwari Naan', 'Cashew, pistachio and coconut.', 3.95::numeric, null, false, 'Contains: gluten, nuts', 1),
    ('Aloo Naan', 'Stuffed with spiced potato.', 3.50::numeric, null, false, 'Contains: gluten', 2),
    ('Keema Naan', 'Stuffed with minced lamb.', 3.95::numeric, null, false, 'Contains: gluten', 3),
    ('Garlic Naan', null, 3.75::numeric, null, false, 'Contains: gluten', 4),
    ('Chilli Naan', null, 3.75::numeric, null, false, 'Contains: gluten', 5),
    ('Laccha Paratha', null, 3.50::numeric, null, false, 'Contains: gluten', 6),
    ('Cheese Naan', null, 3.95::numeric, null, false, 'Contains: gluten, dairy', 7),
    ('Tandoori Roti / Chapati', null, 2.50::numeric, null, false, 'Contains: gluten', 8)
) as v(name, description, price, spice, chefs_pick, allergens, sort_order)
where slug = 'breads';

insert into menu_section (slug, name, short_label, blurb, price_strip, sort_order) values ('sundries', 'Sundries', 'Sundries', null, null, 10);
insert into menu_item (section_id, name, description, price, spice, chefs_pick, allergens, sort_order)
select id, v.* from menu_section, (values
    ('Plain Yoghurt', null, 1.95::numeric, null, false, 'Contains: dairy', 0),
    ('Cucumber Raita', null, 2.50::numeric, null, false, 'Contains: dairy', 1),
    ('Mixed Raita', null, 2.50::numeric, null, false, 'Contains: dairy', 2),
    ('Mixed Pickle', null, 0.90::numeric, null, false, 'Ask staff about allergens', 3),
    ('Mango Chutney', null, 0.90::numeric, null, false, 'Ask staff about allergens', 4),
    ('Mint Sauce', null, 0.90::numeric, null, false, 'Contains: dairy', 5),
    ('Onion Salad', null, 1.00::numeric, null, false, 'Ask staff about allergens', 6)
) as v(name, description, price, spice, chefs_pick, allergens, sort_order)
where slug = 'sundries';

