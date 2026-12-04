package com.aeg.core.distributor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface DistributorRepository extends JpaRepository<Distributor, Long> {

	List<Distributor> findByBranch_IdIn(Collection<Long> branchIds);

	Optional<Distributor> findByBranch_Id(Long branchId);

	List<Distributor> findByBranch_Company_Id(Long companyId);

	@Query("""
			SELECT d FROM Distributor d
			JOIN FETCH d.branch b
			JOIN FETCH b.company
			""")
	List<Distributor> findAllWithBranchAndCompany();
}