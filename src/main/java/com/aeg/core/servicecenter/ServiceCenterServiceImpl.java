package com.aeg.core.servicecenter;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

import com.aeg.core.branch.Branch;
import com.aeg.core.branch.BranchOrganizationRole;
import com.aeg.core.branch.BranchOrganizationRoleSupport;
import com.aeg.core.security.BranchScope;
import com.aeg.core.security.SecurityScopeService;
import com.aeg.core.servicecenter.dto.ServiceCenterRequest;
import com.aeg.core.servicecenter.dto.ServiceCenterResponse;

@Service
@Transactional
public class ServiceCenterServiceImpl implements ServiceCenterService {

	private final ServiceCenterRepository repository;
	private final com.aeg.core.branch.BranchRepository branchRepository;
	private final SecurityScopeService securityScope;
	private final EntityManager entityManager;

	public ServiceCenterServiceImpl(
			ServiceCenterRepository repository,
			com.aeg.core.branch.BranchRepository branchRepository,
			SecurityScopeService securityScope,
			EntityManager entityManager) {
		this.repository = repository;
		this.branchRepository = branchRepository;
		this.securityScope = securityScope;
		this.entityManager = entityManager;
	}

	@Override
	@Transactional(readOnly = true)
	public List<ServiceCenterResponse> findAll() {
		if (securityScope.isAdmin()) {
			return repository.findAll().stream().map(this::toResponse).toList();
		}
		BranchScope scope = securityScope.resolveBranchScope();
		return switch (scope.visibility()) {
			case ALL -> repository.findAll().stream().map(this::toResponse).toList();
			case NONE -> List.of();
			case SCOPED -> repository.findAllFetchedByBranch_IdIn(scope.branchIds()).stream()
					.map(this::toResponse)
					.toList();
		};
	}

	@Override
	@Transactional(readOnly = true)
	public ServiceCenterResponse findById(Long id) {
		ServiceCenter serviceCenter = findEntityById(id);
		securityScope.assertBranchInScope(serviceCenter.getBranchId());
		return toResponse(serviceCenter);
	}

	@Override
	public ServiceCenterResponse create(ServiceCenterRequest request) {
		var branch = branchRepository.findById(request.branchId())
				.orElseThrow(() -> new ResourceNotFoundException("Branch not found with id: " + request.branchId()));
		securityScope.assertBranchInScope(branch.getId());
		validateServiceCenterBranch(branch);
		BranchOrganizationRoleSupport.applyOrganizationRole(branch, BranchOrganizationRole.SERVICE_CENTER);
		branchRepository.save(branch);
		ServiceCenter serviceCenter = new ServiceCenter();
		serviceCenter.setBranch(branch);
		if (request.inclusionDate() != null) {
			serviceCenter.setInclusionDate(request.inclusionDate());
		}
		serviceCenter.setExclusionDate(request.exclusionDate());
		return toResponse(repository.save(serviceCenter));
	}

	@Override
	public ServiceCenterResponse update(Long id, ServiceCenterRequest request) {
		ServiceCenter serviceCenter = findEntityById(id);
		securityScope.assertBranchInScope(serviceCenter.getBranchId());
		var branch = branchRepository.findById(request.branchId())
				.orElseThrow(() -> new ResourceNotFoundException("Branch not found with id: " + request.branchId()));
		securityScope.assertBranchInScope(branch.getId());
		serviceCenter.setBranch(branch);
		if (request.inclusionDate() != null) {
			serviceCenter.setInclusionDate(request.inclusionDate());
		}
		if (request.exclusionDate() != null) {
			serviceCenter.setExclusionDate(request.exclusionDate());
		}
		return toResponse(repository.save(serviceCenter));
	}

	@Override
	public void delete(Long id) {
		ServiceCenter serviceCenter = findEntityById(id);
		securityScope.assertBranchInScope(serviceCenter.getBranchId());
		detachReferences(id);
		ServiceCenter managed = findEntityById(id);
		Branch branch = managed.getBranch();
		if (branch != null && branch.getOrganizationRole() == BranchOrganizationRole.SERVICE_CENTER) {
			BranchOrganizationRoleSupport.applyOrganizationRole(branch, BranchOrganizationRole.NONE);
			branchRepository.save(branch);
		}
		repository.delete(managed);
	}

	private void detachReferences(Long serviceCenterId) {
		entityManager.flush();
		entityManager.createNativeQuery(
				"DELETE FROM public.contratos_centros_servicio WHERE id_centro_servicio = ?1")
				.setParameter(1, serviceCenterId)
				.executeUpdate();
		entityManager.createNativeQuery(
				"UPDATE public.servicios_tecnicos SET id_centro_servicio = NULL WHERE id_centro_servicio = ?1")
				.setParameter(1, serviceCenterId)
				.executeUpdate();
		entityManager.clear();
	}

	private void validateServiceCenterBranch(Branch branch) {
		BranchOrganizationRoleSupport.assertOperationalRoleAllowed(
				branch.getCompany(), BranchOrganizationRole.SERVICE_CENTER);
		BranchOrganizationRoleSupport.assertNotConflictingRole(branch, BranchOrganizationRole.SERVICE_CENTER);
		if (repository.findByBranch_Id(branch.getId()).isPresent()) {
			throw new IllegalArgumentException("Branch already has a service center record");
		}
	}

	private ServiceCenter findEntityById(Long id) {
		return repository.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Service center not found with id: " + id));
	}

	private ServiceCenterResponse toResponse(ServiceCenter serviceCenter) {
		return new ServiceCenterResponse(
				serviceCenter.getId(),
				serviceCenter.getBranchId(),
				serviceCenter.getCreatedAt(),
				serviceCenter.getInclusionDate(),
				serviceCenter.getExclusionDate());
	}
}
