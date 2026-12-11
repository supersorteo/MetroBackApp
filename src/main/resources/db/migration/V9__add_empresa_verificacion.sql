-- Slug para URL pública de empresa
ALTER TABLE empresa ADD COLUMN IF NOT EXISTS slug VARCHAR(100);
CREATE UNIQUE INDEX IF NOT EXISTS idx_empresa_slug ON empresa(slug);

-- Tabla de verificaciones de empresa
CREATE TABLE IF NOT EXISTS empresa_verificacion (
  id               BIGSERIAL PRIMARY KEY,
  empresa_id       BIGINT NOT NULL REFERENCES empresa(id) ON DELETE CASCADE,
  plan_months      INT NOT NULL,
  amount_usd       DECIMAL(10,2),
  payment_method   VARCHAR(20) NOT NULL DEFAULT 'WHATSAPP',
  status           VARCHAR(30) NOT NULL DEFAULT 'PENDING_WHATSAPP',
  starts_at        TIMESTAMP,
  expires_at       TIMESTAMP,
  created_at       TIMESTAMP DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_ev_empresa_id ON empresa_verificacion(empresa_id);
CREATE INDEX IF NOT EXISTS idx_ev_status     ON empresa_verificacion(status);

-- Precios de verificacion en el panel admin (editables por pais, en USD)
ALTER TABLE admin_panel ADD COLUMN IF NOT EXISTS precio_verif_3m_usd  DECIMAL(10,2) DEFAULT 8.00;
ALTER TABLE admin_panel ADD COLUMN IF NOT EXISTS precio_verif_6m_usd  DECIMAL(10,2) DEFAULT 14.00;
ALTER TABLE admin_panel ADD COLUMN IF NOT EXISTS precio_verif_12m_usd DECIMAL(10,2) DEFAULT 21.00;
