-- Asigna slugs únicos a las empresas creadas antes de agregar la columna slug.
-- El ID evita colisiones entre empresas con el mismo nombre.
UPDATE empresa
SET slug = left(
    coalesce(
            nullif(
                btrim(regexp_replace(
                lower(
                    translate(trim(coalesce(name, '')),
                        'áéíóúàèìòùäëïöüâêîôûãõñÁÉÍÓÚÀÈÌÒÙÄËÏÖÜÂÊÎÔÛÃÕÑ',
                        'aeiouaeiouaeiouaeiouaonAEIOUAEIOUAEIOUAEIOUAON')
                ),
                    '[^a-z0-9]+', '-', 'g'
                ), '-'),
            ''
        ),
        'empresa'
    ),
    88
) || '-' || id
WHERE slug IS NULL;
