-- =====================================================================
-- V12 - New brand palette for CS viajes y comisiones (web redesign):
-- primary #1D4ED8 (blue), secondary #FACC15 (yellow).
-- Only updates the colors seeded in V2, so a value the company changed
-- on its own is never overwritten. (V11 is skipped on purpose: an
-- auto-generated V11 existed for a while and was removed.)
-- =====================================================================

UPDATE company
SET primary_color   = '#1D4ED8',
    secondary_color = '#FACC15'
WHERE slug = 'cs-viajes-y-comisiones'
  AND upper(primary_color)   = '#0548B0'
  AND upper(secondary_color) = '#FDE718';
