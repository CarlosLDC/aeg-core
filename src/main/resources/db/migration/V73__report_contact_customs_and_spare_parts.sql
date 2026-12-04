-- Contacto del proveedor de software, inventario en aduanas y catálogo de repuestos.

ALTER TABLE software
    ADD COLUMN contacto varchar(120),
    ADD COLUMN email varchar(160),
    ADD COLUMN telefono varchar(40);

CREATE TABLE parametros_reporte (
    id smallint PRIMARY KEY,
    inventario_aduanas integer NOT NULL DEFAULT 0,
    CONSTRAINT parametros_reporte_singleton CHECK (id = 1),
    CONSTRAINT parametros_reporte_aduanas_nonneg CHECK (inventario_aduanas >= 0)
);

INSERT INTO parametros_reporte (id, inventario_aduanas) VALUES (1, 0);

CREATE TABLE repuestos (
    id bigserial PRIMARY KEY,
    codigo varchar(40) NOT NULL,
    descripcion varchar(200) NOT NULL,
    cantidad integer NOT NULL DEFAULT 0,
    unidad varchar(20) NOT NULL DEFAULT 'UND',
    observaciones varchar(500),
    CONSTRAINT repuestos_cantidad_nonneg CHECK (cantidad >= 0)
);

CREATE UNIQUE INDEX repuestos_codigo_lower_idx ON repuestos (lower(codigo));
