package com.aeg.core.commercial;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface FacturaComercialRepository extends JpaRepository<FacturaComercial, Long> {

    @EntityGraph(attributePaths = {
            "company",
            "distributor", "distributor.branch", "distributor.branch.company",
            "client", "client.branch", "client.branch.company",
            "clienteComercial"
    })
    List<FacturaComercial> findAllByOrderByCreatedAtDesc();

    @Override
    @EntityGraph(attributePaths = {
            "company",
            "distributor", "distributor.branch", "distributor.branch.company",
            "client", "client.branch", "client.branch.company",
            "clienteComercial"
    })
    Optional<FacturaComercial> findById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT f FROM FacturaComercial f WHERE f.id = :id")
    Optional<FacturaComercial> findByIdForUpdate(@Param("id") Long id);

    List<FacturaComercial> findByNumeroFactura(String numeroFactura);

    boolean existsByNumeroFacturaIgnoreCase(String numeroFactura);

    boolean existsByNumeroFacturaIgnoreCaseAndIdNot(String numeroFactura, Long id);

    List<FacturaComercial> findByModalidad(String modalidad);

    List<FacturaComercial> findByEstadoCobro(String estadoCobro);

    List<FacturaComercial> findTop25ByCompany_IdOrderByCreatedAtDesc(Long companyId);
}
