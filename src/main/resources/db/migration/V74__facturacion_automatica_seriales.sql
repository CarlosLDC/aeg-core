-- V74: Facturación automática FIFO.
-- facturas_comerciales sigue siendo la orden y la bolsa de pagos.
-- Las facturas legales (varias por orden) viven en facturas_emitidas.

ALTER TABLE public.facturas_comerciales
    ADD COLUMN monto_minimo NUMERIC(12, 2),
    ADD COLUMN facturacion_automatica BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE public.facturas_comerciales
    ADD CONSTRAINT chk_facturas_comerciales_monto_minimo
        CHECK (monto_minimo IS NULL OR monto_minimo >= 0);

ALTER TABLE public.pagos_comerciales
    ADD COLUMN moneda VARCHAR(10) NOT NULL DEFAULT 'USD',
    ADD COLUMN tasa_cambio NUMERIC(12, 4) NOT NULL DEFAULT 1,
    ADD COLUMN monto_original NUMERIC(14, 2);

UPDATE public.pagos_comerciales
SET monto_original = monto
WHERE monto_original IS NULL;

ALTER TABLE public.pagos_comerciales
    ADD CONSTRAINT chk_pagos_comerciales_tasa_cambio
        CHECK (tasa_cambio > 0);

CREATE TABLE public.factura_comercial_items (
    id BIGSERIAL PRIMARY KEY,
    id_factura_comercial BIGINT NOT NULL REFERENCES public.facturas_comerciales(id) ON DELETE CASCADE,
    id_modelo_impresora BIGINT NOT NULL REFERENCES public.modelos_impresora(id),
    cantidad INT NOT NULL,
    precio_unitario NUMERIC(12, 2) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_factura_comercial_items_cantidad CHECK (cantidad > 0),
    CONSTRAINT chk_factura_comercial_items_precio CHECK (precio_unitario >= 0)
);

CREATE INDEX idx_factura_comercial_items_factura
    ON public.factura_comercial_items (id_factura_comercial);

CREATE TABLE public.guias_despacho (
    id BIGSERIAL PRIMARY KEY,
    nro_guia VARCHAR(50) NOT NULL,
    id_factura_comercial BIGINT NOT NULL REFERENCES public.facturas_comerciales(id),
    fecha_despacho TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    estado VARCHAR(30) NOT NULL DEFAULT 'emitida',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_guias_despacho_estado CHECK (estado IN ('emitida', 'anulada'))
);

CREATE UNIQUE INDEX guias_despacho_nro_guia_lower_uq
    ON public.guias_despacho (lower(btrim(nro_guia)));

CREATE INDEX idx_guias_despacho_factura
    ON public.guias_despacho (id_factura_comercial);

CREATE TABLE public.guia_despacho_items (
    id BIGSERIAL PRIMARY KEY,
    id_guia_despacho BIGINT NOT NULL REFERENCES public.guias_despacho(id) ON DELETE CASCADE,
    id_factura_comercial_item BIGINT NOT NULL REFERENCES public.factura_comercial_items(id),
    id_impresora BIGINT NOT NULL REFERENCES public.impresoras(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT guia_despacho_items_impresora_key UNIQUE (id_impresora)
);

CREATE INDEX idx_guia_despacho_items_guia
    ON public.guia_despacho_items (id_guia_despacho);

CREATE INDEX idx_guia_despacho_items_linea
    ON public.guia_despacho_items (id_factura_comercial_item);

CREATE TABLE public.facturas_emitidas (
    id BIGSERIAL PRIMARY KEY,
    id_factura_comercial BIGINT NOT NULL REFERENCES public.facturas_comerciales(id),
    numero_factura VARCHAR(50),
    nro_control VARCHAR(50),
    total NUMERIC(12, 2) NOT NULL,
    tasa_bcv NUMERIC(12, 4),
    estado VARCHAR(30) NOT NULL DEFAULT 'emitida',
    fecha_emision TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_facturas_emitidas_estado CHECK (estado IN ('emitida', 'anulada')),
    CONSTRAINT chk_facturas_emitidas_total CHECK (total >= 0)
);

CREATE UNIQUE INDEX facturas_emitidas_numero_factura_lower_uq
    ON public.facturas_emitidas (lower(btrim(numero_factura)))
    WHERE numero_factura IS NOT NULL;

CREATE UNIQUE INDEX facturas_emitidas_nro_control_lower_uq
    ON public.facturas_emitidas (lower(btrim(nro_control)))
    WHERE nro_control IS NOT NULL;

CREATE INDEX idx_facturas_emitidas_factura
    ON public.facturas_emitidas (id_factura_comercial);

CREATE TABLE public.factura_emitida_items (
    id BIGSERIAL PRIMARY KEY,
    id_factura_emitida BIGINT NOT NULL REFERENCES public.facturas_emitidas(id) ON DELETE CASCADE,
    id_guia_despacho_item BIGINT NOT NULL REFERENCES public.guia_despacho_items(id),
    serial_fiscal TEXT NOT NULL,
    precio_unitario NUMERIC(12, 2) NOT NULL
);

CREATE UNIQUE INDEX factura_emitida_items_guia_item_uq
    ON public.factura_emitida_items (id_guia_despacho_item);

CREATE INDEX idx_factura_emitida_items_factura
    ON public.factura_emitida_items (id_factura_emitida);
