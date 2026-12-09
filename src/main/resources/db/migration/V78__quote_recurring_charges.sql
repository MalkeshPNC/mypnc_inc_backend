ALTER TABLE tblquotes
    ADD COLUMN recurring_charges VARCHAR(200) NULL;

ALTER TABLE tblquote_quantities
    ADD COLUMN recurring_charge DECIMAL(12, 2) NULL;
