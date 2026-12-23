-- =====================================================================
-- V13 - Contact data the company shows to its customers on the website.
-- Optional: what is NULL is not shown. The phone is stored in the
-- canonical form of the company's country (see PhoneFormat).
-- =====================================================================

ALTER TABLE company
    ADD COLUMN whatsapp VARCHAR(30),
    ADD COLUMN email    VARCHAR(254);
