package com.aeg.core.sparepart;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.aeg.core.servicecenter.ResourceNotFoundException;
import com.aeg.core.sparepart.dto.SparePartRequest;
import com.aeg.core.sparepart.dto.SparePartResponse;

@Service
@Transactional
public class SparePartService {

    private final SparePartRepository repository;

    public SparePartService(SparePartRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<SparePartResponse> findAll() {
        return repository.findAllByOrderByCodeAsc().stream().map(SparePartService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public SparePartResponse findById(Long id) {
        return toResponse(findEntity(id));
    }

    public SparePartResponse create(SparePartRequest request) {
        String code = required(request.code(), "El código del repuesto es obligatorio.");
        if (repository.existsByCodeIgnoreCase(code)) {
            throw new IllegalArgumentException("Ya existe un repuesto con el código " + code + ".");
        }
        SparePart part = new SparePart();
        apply(part, request, code);
        return toResponse(repository.save(part));
    }

    public SparePartResponse update(Long id, SparePartRequest request) {
        SparePart part = findEntity(id);
        String code = required(request.code(), "El código del repuesto es obligatorio.");
        if (repository.existsByCodeIgnoreCaseAndIdNot(code, id)) {
            throw new IllegalArgumentException("Ya existe un repuesto con el código " + code + ".");
        }
        apply(part, request, code);
        return toResponse(repository.save(part));
    }

    public void delete(Long id) {
        repository.delete(findEntity(id));
    }

    private SparePart findEntity(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Repuesto no encontrado con id: " + id));
    }

    private static void apply(SparePart part, SparePartRequest request, String code) {
        String description = required(request.description(), "La descripción del repuesto es obligatoria.");
        if (request.quantity() == null || request.quantity() < 0) {
            throw new IllegalArgumentException("La cantidad del repuesto no puede ser negativa.");
        }
        String unit = request.unit() == null ? "" : request.unit().trim();
        part.setCode(code);
        part.setDescription(description);
        part.setQuantity(request.quantity());
        part.setUnit(unit.isEmpty() ? "UND" : unit);
        part.setNotes(blankToNull(request.notes()));
    }

    private static String required(String value, String message) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return text;
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() ? null : text;
    }

    private static SparePartResponse toResponse(SparePart part) {
        return new SparePartResponse(
                part.getId(),
                part.getCode(),
                part.getDescription(),
                part.getQuantity(),
                part.getUnit(),
                part.getNotes());
    }
}
