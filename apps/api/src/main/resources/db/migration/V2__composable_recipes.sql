-- How much one batch of a recipe makes ("200 g" of curry paste). Scales a sub-recipe to the amount a parent uses.
alter table recipes
    add column yield_qty  numeric,
    add column yield_unit text,
    add constraint recipes_yield_qty check (yield_qty is null or yield_qty > 0);

-- A step use that can be made with another recipe instead of bought. The cook picks make or buy.
alter table node_ingredients
    add column recipe_id bigint references recipes (id) on delete set null;

create index node_ingredients_recipe_idx
    on node_ingredients (recipe_id)
    where recipe_id is not null;

-- Recipes that go well with this one (a side, a sauce, bread).
create table recipe_links
(
    recipe_id        bigint  not null references recipes (id) on delete cascade,
    linked_recipe_id bigint  not null references recipes (id) on delete cascade,
    ord              integer not null default 0,
    note             text    not null default '',
    primary key (recipe_id, linked_recipe_id),
    constraint recipe_links_not_self check (recipe_id <> linked_recipe_id)
);

create index recipe_links_linked_idx
    on recipe_links (linked_recipe_id);
