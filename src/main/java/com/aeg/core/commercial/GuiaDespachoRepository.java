package com.aeg.core.commercial;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface GuiaDespachoRepository extends JpaRepository<GuiaDespacho, Long> {

    List<GuiaDespacho> findByFacturaComercial_IdOrderByIdAsc(Long facturaComercialId);

    boolean existsByFacturaComercial_Id(Long facturaComercialId);

    boolean existsByNroGuiaIgnoreCase(String nroGuia);
}
