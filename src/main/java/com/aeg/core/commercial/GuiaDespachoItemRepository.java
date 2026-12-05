package com.aeg.core.commercial;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GuiaDespachoItemRepository extends JpaRepository<GuiaDespachoItem, Long> {

    long countByFacturaComercialItem_Id(Long facturaComercialItemId);

    boolean existsByImpresora_Id(Long impresoraId);

    @Query("""
            SELECT gi FROM GuiaDespachoItem gi
            JOIN FETCH gi.impresora imp
            LEFT JOIN FETCH imp.model
            JOIN FETCH gi.facturaComercialItem linea
            JOIN FETCH linea.model
            WHERE gi.guiaDespacho.facturaComercial.id = :ordenId
            ORDER BY gi.id ASC
            """)
    List<GuiaDespachoItem> findByOrdenId(@Param("ordenId") Long ordenId);

    @Query("""
            SELECT gi FROM GuiaDespachoItem gi
            JOIN FETCH gi.guiaDespacho g
            JOIN FETCH gi.facturaComercialItem linea
            JOIN FETCH gi.impresora impresora
            WHERE g.facturaComercial.id = :ordenId
              AND g.estado = 'emitida'
              AND NOT EXISTS (
                  SELECT fi.id FROM FacturaEmitidaItem fi
                  WHERE fi.guiaDespachoItem.id = gi.id
              )
            ORDER BY gi.id ASC
            """)
    List<GuiaDespachoItem> findPendingByOrdenId(@Param("ordenId") Long ordenId);

    @Query("""
            SELECT gi.guiaDespacho.facturaComercial.id, COUNT(gi)
            FROM GuiaDespachoItem gi
            WHERE gi.guiaDespacho.estado = 'emitida'
            GROUP BY gi.guiaDespacho.facturaComercial.id
            """)
    List<Object[]> countDispatchedGroupedByOrdenId();

    @Query("""
            SELECT COUNT(gi)
            FROM GuiaDespachoItem gi
            WHERE gi.guiaDespacho.facturaComercial.id = :ordenId
              AND gi.guiaDespacho.estado = 'emitida'
            """)
    long countDispatchedByOrdenId(@Param("ordenId") Long ordenId);

    @Query("""
            SELECT gi.facturaComercialItem.id, COUNT(gi)
            FROM GuiaDespachoItem gi
            WHERE gi.guiaDespacho.facturaComercial.id = :ordenId
              AND gi.guiaDespacho.estado = 'emitida'
            GROUP BY gi.facturaComercialItem.id
            """)
    List<Object[]> countDispatchedByLineForOrdenId(@Param("ordenId") Long ordenId);
}
