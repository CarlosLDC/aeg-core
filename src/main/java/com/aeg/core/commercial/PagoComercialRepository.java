package com.aeg.core.commercial;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface PagoComercialRepository extends JpaRepository<PagoComercial, Long> {

    @EntityGraph(attributePaths = {
            "facturaComercial",
            "facturaComercial.company",
            "facturaComercial.distributor", "facturaComercial.distributor.branch", "facturaComercial.distributor.branch.company",
            "facturaComercial.client", "facturaComercial.client.branch", "facturaComercial.client.branch.company",
            "facturaComercial.clienteComercial",
            "registeredBy"
    })
    List<PagoComercial> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {
            "facturaComercial",
            "facturaComercial.company",
            "facturaComercial.distributor", "facturaComercial.distributor.branch", "facturaComercial.distributor.branch.company",
            "facturaComercial.client", "facturaComercial.client.branch", "facturaComercial.client.branch.company",
            "facturaComercial.clienteComercial",
            "registeredBy"
    })
    List<PagoComercial> findAllByOrderByFechaPagoDescIdDesc();

    @Override
    @EntityGraph(attributePaths = {
            "facturaComercial",
            "facturaComercial.company",
            "facturaComercial.distributor", "facturaComercial.distributor.branch", "facturaComercial.distributor.branch.company",
            "facturaComercial.client", "facturaComercial.client.branch", "facturaComercial.client.branch.company",
            "facturaComercial.clienteComercial",
            "registeredBy"
    })
    Optional<PagoComercial> findById(Long id);

    List<PagoComercial> findByFacturaComercial_Id(Long facturaComercialId);

    @EntityGraph(attributePaths = {
            "facturaComercial",
            "facturaComercial.company",
            "facturaComercial.distributor", "facturaComercial.distributor.branch", "facturaComercial.distributor.branch.company",
            "facturaComercial.client", "facturaComercial.client.branch", "facturaComercial.client.branch.company",
            "facturaComercial.clienteComercial",
            "registeredBy"
    })
    List<PagoComercial> findByFacturaComercial_IdOrderByCreatedAtDesc(Long facturaComercialId);

    @EntityGraph(attributePaths = {
            "facturaComercial",
            "facturaComercial.company",
            "facturaComercial.distributor", "facturaComercial.distributor.branch", "facturaComercial.distributor.branch.company",
            "facturaComercial.client", "facturaComercial.client.branch", "facturaComercial.client.branch.company",
            "facturaComercial.clienteComercial",
            "registeredBy"
    })
    List<PagoComercial> findByFacturaComercial_IdOrderByFechaPagoDescIdDesc(Long facturaComercialId);

    long countByFacturaComercial_Id(Long facturaComercialId);

    @Query("""
            SELECT COALESCE(SUM(p.monto), 0)
            FROM PagoComercial p
            WHERE p.facturaComercial.id = :facturaComercialId
            """)
    BigDecimal sumMontoByFacturaComercialId(@Param("facturaComercialId") Long facturaComercialId);

    @Query("""
            SELECT p.facturaComercial.id, COUNT(p), COALESCE(SUM(p.monto), 0)
            FROM PagoComercial p
            GROUP BY p.facturaComercial.id
            """)
    List<Object[]> summarizePaymentsByFacturaComercialId();

    List<PagoComercial> findByMetodoBanco(String metodoBanco);
}
