CREATE TABLE verificacion_payment_order (
  id BIGSERIAL PRIMARY KEY,
  external_id VARCHAR(80) NOT NULL UNIQUE,
  empresa_id BIGINT NOT NULL,
  user_code VARCHAR(50) NOT NULL,
  provider VARCHAR(20) NOT NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
  status_detail VARCHAR(255),
  country_code CHAR(2) NOT NULL,
  currency_code CHAR(3) NOT NULL,
  plan_months INT NOT NULL,
  amount_usd NUMERIC(10,2) NOT NULL,
  exchange_rate_applied NUMERIC(12,4),
  amount NUMERIC(12,2) NOT NULL,
  payer_name VARCHAR(150) NOT NULL,
  payer_email VARCHAR(254) NOT NULL,
  payer_phone VARCHAR(50),
  payer_document VARCHAR(50),
  provider_payment_id VARCHAR(100),
  redirect_url TEXT,
  notification_url TEXT,
  raw_provider_payload TEXT,
  empresa_verificacion_id BIGINT,
  created_at TIMESTAMP NOT NULL DEFAULT NOW(),
  paid_at TIMESTAMP,
  updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_vpo_empresa_id ON verificacion_payment_order(empresa_id);
CREATE INDEX idx_vpo_status ON verificacion_payment_order(status);
