-- What each company writes for the home page of its website. All of it is optional: without it, the website uses
-- general texts and shows no image, so nothing changes until a company loads something.

ALTER TABLE company
    ADD COLUMN tagline   VARCHAR(80),
    ADD COLUMN terms     VARCHAR(1000),
    ADD COLUMN cover_key VARCHAR(60);    -- image of the home page (see FileStorage)

ALTER TABLE offering
    ADD COLUMN description VARCHAR(200);
