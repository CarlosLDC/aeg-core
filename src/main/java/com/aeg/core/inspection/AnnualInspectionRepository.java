package com.aeg.core.inspection;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AnnualInspectionRepository extends JpaRepository<AnnualInspection, Long> {

	List<AnnualInspection> findByPrinter_IdIn(Collection<Long> printerIds);

	List<AnnualInspection> findByPrinter_IdOrderByCreatedAtAsc(Long printerId);

	boolean existsByInspectorUser_Id(Long userId);

	Optional<AnnualInspection> findByPrinter_IdAndMqttQrCodigo(Long printerId, String mqttQrCodigo);

	List<AnnualInspection> findByPrinter_IdAndMqttRegistroImpresoraIgnoreCase(
			Long printerId,
			String mqttRegistroImpresora);

	@Query("""
			SELECT i FROM AnnualInspection i
			JOIN FETCH i.printer
			JOIN FETCH i.inspectorUser
			ORDER BY i.inspectionDate ASC, i.id ASC
			""")
	List<AnnualInspection> findAllForReport();
}
