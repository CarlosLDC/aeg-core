package com.aeg.core.commercial;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FacturaEmitidaRepository extends JpaRepository<FacturaEmitida, Long> {

    List<FacturaEmitida> findByFacturaComercial_IdOrderByIdAsc(Long facturaComercialId);

    boolean existsByFacturaComercial_Id(Long facturaComercialId);

    boolean existsByNumeroFacturaIgnoreCaseAndIdNot(String numeroFactura, Long id);

    boolean existsByNroControlIgnoreCaseAndIdNot(String nroControl, Long id);

    @Query("""
            SELECT COALESCE(SUM(f.total), 0)
            FROM FacturaEmitida f
            WHERE f.facturaComercial.id = :ordenId
              AND f.estado = 'emitida'
            """)
    BigDecimal sumTotalEmitidaByOrdenId(@Param("ordenId") Long ordenId);
}
