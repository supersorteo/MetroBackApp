CREATE TABLE IF NOT EXISTS pdf_mensual (
    pais           VARCHAR(10)  PRIMARY KEY,
    mes            INTEGER      NOT NULL,
    anio           INTEGER      NOT NULL,
    nombre_archivo VARCHAR(150) NOT NULL,
    contenido      BYTEA        NOT NULL,
    tamano         BIGINT       NOT NULL,
    actualizado_en TIMESTAMP(6) NOT NULL
);
