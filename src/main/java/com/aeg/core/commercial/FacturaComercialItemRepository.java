package com.aeg.core.commercial;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FacturaComercialItemRepository extends JpaRepository<FacturaComercialItem, Long> {

    @Query("""
            SELECT i FROM FacturaComercialItem i
            JOIN FETCH i.model
            WHERE i.facturaComercial.id = :facturaComercialId
            ORDER BY i.id ASC
            """)
    List<FacturaComercialItem> findByFacturaComercialIdWithModel(
            @Param("facturaComercialId") Long facturaComercialId);

    @Query("""
            SELECT i FROM FacturaComercialItem i
            JOIN FETCH i.model
            WHERE i.id IN :ids
            """)
    List<FacturaComercialItem> findAllByIdInWithModel(@Param("ids") Collection<Long> ids);

    @Query("""
            SELECT i.facturaComercial.id, COALESCE(SUM(i.cantidad), 0)
            FROM FacturaComercialItem i
            GROUP BY i.facturaComercial.id
            """)
    List<Object[]> summarizeUnitsByOrdenId();

    @Query("""
            SELECT COALESCE(SUM(i.cantidad), 0)
            FROM FacturaComercialItem i
            WHERE i.facturaComercial.id = :ordenId
            """)
    Long sumUnitsByOrdenId(@Param("ordenId") Long ordenId);

    void deleteByFacturaComercial_Id(Long facturaComercialId);
}
