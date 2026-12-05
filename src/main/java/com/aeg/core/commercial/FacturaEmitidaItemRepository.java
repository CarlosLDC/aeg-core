package com.aeg.core.commercial;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FacturaEmitidaItemRepository extends JpaRepository<FacturaEmitidaItem, Long> {

    @Query("""
            SELECT i FROM FacturaEmitidaItem i
            JOIN FETCH i.facturaEmitida
            JOIN FETCH i.guiaDespachoItem
            WHERE i.facturaEmitida.facturaComercial.id = :ordenId
            ORDER BY i.id ASC
            """)
    List<FacturaEmitidaItem> findByOrdenId(@Param("ordenId") Long ordenId);

    @Query("""
            SELECT i.facturaEmitida.facturaComercial.id, COUNT(i)
            FROM FacturaEmitidaItem i
            WHERE i.facturaEmitida.estado = 'emitida'
            GROUP BY i.facturaEmitida.facturaComercial.id
            """)
    List<Object[]> countBilledGroupedByOrdenId();

    @Query("""
            SELECT COUNT(i)
            FROM FacturaEmitidaItem i
            WHERE i.facturaEmitida.facturaComercial.id = :ordenId
              AND i.facturaEmitida.estado = 'emitida'
            """)
    long countBilledByOrdenId(@Param("ordenId") Long ordenId);

    @Query("""
            SELECT i.guiaDespachoItem.impresora.id, i.facturaEmitida.numeroFactura
            FROM FacturaEmitidaItem i
            WHERE i.facturaEmitida.estado = 'emitida'
              AND i.facturaEmitida.numeroFactura IS NOT NULL
              AND TRIM(i.facturaEmitida.numeroFactura) <> ''
            """)
    List<Object[]> findBilledInvoiceNumbersByPrinterId();
}
