CREATE TABLE IF NOT EXISTS ajuste_precio_material_admin (
    id         BIGSERIAL PRIMARY KEY,
    pais       VARCHAR(100) NOT NULL UNIQUE,
    factor     NUMERIC(14,6) NOT NULL DEFAULT 1,
    updated_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS ajuste_precio_material_admin_historial (
    id               BIGSERIAL PRIMARY KEY,
    pais             VARCHAR(100) NOT NULL,
    tipo             VARCHAR(20) NOT NULL,
    porcentaje       NUMERIC(10,4),
    factor_resultado NUMERIC(14,6) NOT NULL,
    created_at       TIMESTAMP
);
