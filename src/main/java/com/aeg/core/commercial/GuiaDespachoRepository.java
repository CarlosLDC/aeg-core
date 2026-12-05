package com.aeg.core.commercial;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface GuiaDespachoRepository extends JpaRepository<GuiaDespacho, Long> {

    @EntityGraph(attributePaths = {
            "createdBy",
            "distributor",
            "distributor.branch",
            "distributor.branch.company"
    })
    List<GuiaDespacho> findByFacturaComercial_IdOrderByIdAsc(Long facturaComercialId);

    boolean existsByFacturaComercial_Id(Long facturaComercialId);

    boolean existsByNroGuiaIgnoreCase(String nroGuia);

    Optional<GuiaDespacho> findTopByOrderByIdDesc();
}
