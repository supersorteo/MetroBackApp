package com.example.bdMetro.controller;

import com.example.bdMetro.entity.TareaPersonalizada;
import com.example.bdMetro.services.TareaPersonalizadaService;
import com.example.bdMetro.util.Ownership;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tareas-personalizadas")
public class TareaPersonalizadaController {

    @Autowired
    private TareaPersonalizadaService service;

    // 401 sin código: la cola offline conserva el cambio y lo reintenta al volver a iniciar sesión
    private HttpStatus denial(Long id, String callerCode) {
        if (callerCode == null || callerCode.isBlank()) return HttpStatus.UNAUTHORIZED;
        boolean owned = service.getById(id)
                .filter(t -> Ownership.isOwner(callerCode, t.getUserCode()))
                .isPresent();
        return owned ? null : HttpStatus.NOT_FOUND;
    }

    @GetMapping("/by-user/{userCode}")
    public List<TareaPersonalizada> getByUser(@PathVariable String userCode) {
        return service.getByUserCode(userCode);
    }

    @PostMapping
    public TareaPersonalizada create(@RequestBody TareaPersonalizada tarea) {
        return service.create(tarea);
    }

    @PutMapping("/{id}")
    public ResponseEntity<TareaPersonalizada> update(@PathVariable Long id, @RequestBody TareaPersonalizada details,
                                                     @RequestHeader(value = "X-User-Code", required = false) String callerCode) {
        HttpStatus denied = denial(id, callerCode);
        if (denied != null) return ResponseEntity.status(denied).build();
        return ResponseEntity.ok(service.update(id, details));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable Long id,
                                    @RequestHeader(value = "X-User-Code", required = false) String callerCode) {
        HttpStatus denied = denial(id, callerCode);
        if (denied != null) return ResponseEntity.status(denied).build();
        try {
            service.delete(id);
            return ResponseEntity.noContent().build();
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
