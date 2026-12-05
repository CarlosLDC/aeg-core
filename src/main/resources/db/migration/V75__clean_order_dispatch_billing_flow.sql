-- V75: Reinicio limpio del flujo Orden -> Pagos -> Guía de Despacho (Soporte) -> Facturas Emitidas (Finanzas).
-- Agrega soporte de unidades mínimas, estrategia FIFO/GREEDY, trazabilidad de distribuidora/usuario en guías
-- y auditoría de numeración fiscal en facturas emitidas.

ALTER TABLE public.facturas_comerciales
    ADD COLUMN IF NOT EXISTS unidades_minimas INT NULL,
    ADD COLUMN IF NOT EXISTS estrategia_facturacion VARCHAR(20) NOT NULL DEFAULT 'FIFO',
    ADD COLUMN IF NOT EXISTS notas TEXT NULL;

ALTER TABLE public.facturas_comerciales
    ALTER COLUMN facturacion_automatica SET DEFAULT TRUE;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_facturas_comerciales_unidades_minimas'
    ) THEN
        ALTER TABLE public.facturas_comerciales
            ADD CONSTRAINT chk_facturas_comerciales_unidades_minimas
            CHECK (unidades_minimas IS NULL OR unidades_minimas >= 0);
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'chk_facturas_comerciales_estrategia_facturacion'
    ) THEN
        ALTER TABLE public.facturas_comerciales
            ADD CONSTRAINT chk_facturas_comerciales_estrategia_facturacion
            CHECK (estrategia_facturacion IN ('FIFO', 'GREEDY'));
    END IF;
END $$;

ALTER TABLE public.guias_despacho
    ADD COLUMN IF NOT EXISTS id_distribuidor BIGINT NULL REFERENCES public.distribuidores(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS created_by BIGINT NULL REFERENCES public.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS notas TEXT NULL;

CREATE INDEX IF NOT EXISTS idx_guias_despacho_distribuidor
    ON public.guias_despacho (id_distribuidor);

ALTER TABLE public.facturas_emitidas
    ADD COLUMN IF NOT EXISTS numbered_by BIGINT NULL REFERENCES public.users(id) ON DELETE SET NULL,
    ADD COLUMN IF NOT EXISTS numbered_at TIMESTAMPTZ NULL;
