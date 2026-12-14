ALTER TABLE membership_payment_order ALTER COLUMN raw_provider_payload TYPE TEXT USING raw_provider_payload::text;
