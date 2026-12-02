ALTER TABLE membership_payment_order ADD COLUMN IF NOT EXISTS source_code VARCHAR(20);
ALTER TABLE paypal_payment_order ADD COLUMN IF NOT EXISTS source_code VARCHAR(20);
