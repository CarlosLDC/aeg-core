package com.aeg.core.commercial;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FacturaEmitidaItemRepository extends JpaRepository<FacturaEmitidaItem, Long> {

    @Query("""
            SELECT i FROM FacturaEmitidaItem i
            WHERE i.facturaEmitida.facturaComercial.id = :ordenId
            ORDER BY i.id ASC
            """)
    List<FacturaEmitidaItem> findByOrdenId(@Param("ordenId") Long ordenId);
}
