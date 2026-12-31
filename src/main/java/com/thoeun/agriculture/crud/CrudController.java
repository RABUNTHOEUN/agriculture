package com.thoeun.agriculture.crud;

import com.thoeun.agriculture.response.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;

import static org.springframework.http.HttpStatus.CREATED;

/**
 * The standard endpoints for one resource. Subclasses only add {@code @RestController} and
 * {@code @RequestMapping("${api.prefix}/<resource>")}. Errors (404, 409, 400) are mapped by
 * GlobalExceptionHandler and ValidationExceptionHandler.
 */
public abstract class CrudController<E> {

    private final CrudService<E> service;
    private final String name;

    protected CrudController(CrudService<E> service, String name) {
        this.service = service;
        this.name = name;
    }

    @GetMapping
    public ResponseEntity<ApiResponse> list() {
        return ResponseEntity.ok(new ApiResponse("Success", service.list()));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse> get(@PathVariable Long id) {
        return ResponseEntity.ok(new ApiResponse("Found", service.get(id)));
    }

    @PostMapping
    public ResponseEntity<ApiResponse> create(@Valid @RequestBody E entity) {
        return ResponseEntity.status(CREATED).body(new ApiResponse(name + " created", service.create(entity)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ApiResponse> update(@PathVariable Long id, @Valid @RequestBody E entity) {
        return ResponseEntity.ok(new ApiResponse(name + " updated", service.update(id, entity)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.ok(new ApiResponse(name + " deleted", null));
    }
}
