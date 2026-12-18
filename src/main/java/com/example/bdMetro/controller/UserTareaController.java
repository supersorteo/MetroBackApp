package com.example.bdMetro.controller;

import com.example.bdMetro.entity.UserTarea;
import com.example.bdMetro.services.UserTareaService;
import com.example.bdMetro.util.Ownership;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/user-tareas")
public class UserTareaController {

    @Autowired
    private UserTareaService userTareaService;

    // DISABLED: devolvía las tareas de todos los usuarios con sus códigos — usar /by-user/{userCode}
    // @GetMapping
    // public ResponseEntity<?> getAllTareas() {
    //     List<UserTarea> tareas = userTareaService.getAllTareas();
    //     if (tareas.isEmpty()) {
    //         return ResponseEntity.status(HttpStatus.NOT_FOUND)
    //                 .body(Map.of("error", "No se encontraron tareas"));
    //     }
    //     return ResponseEntity.ok(tareas);
    // }

    @GetMapping
    public ResponseEntity<Void> listadoDeshabilitado() {
        return ResponseEntity.notFound().build();
    }

    // 401 sin código: la cola offline conserva el cambio y lo reintenta al volver a iniciar sesión
    private HttpStatus denial(Long id, String callerCode) {
        if (callerCode == null || callerCode.isBlank()) return HttpStatus.UNAUTHORIZED;
        boolean owned = userTareaService.getUserTareaById(id)
                .filter(t -> Ownership.isOwner(callerCode, t.getUserCode()))
                .isPresent();
        return owned ? null : HttpStatus.NOT_FOUND;
    }

    @GetMapping("/by-user/{userCode}")
    public List<UserTarea> getTareasByUserCode(@PathVariable String userCode) {
        return userTareaService.getTareasByUserCode(userCode);
    }

    @GetMapping("/{id}")
    public ResponseEntity<UserTarea> getUserTareaById(@PathVariable Long id,
                                                     @RequestHeader(value = "X-User-Code", required = false) String callerCode) {
        HttpStatus denied = denial(id, callerCode);
        if (denied != null) return ResponseEntity.status(denied).build();
        Optional<UserTarea> userTarea = userTareaService.getUserTareaById(id);
        return userTarea.map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    public UserTarea addUserTarea(@RequestBody UserTarea userTarea) {
        return userTareaService.addUserTarea(userTarea);
    }

    @PutMapping("/{id}")
    public ResponseEntity<UserTarea> updateUserTarea(@PathVariable Long id, @RequestBody UserTarea userTareaDetails,
                                                     @RequestHeader(value = "X-User-Code", required = false) String callerCode) {
        HttpStatus denied = denial(id, callerCode);
        if (denied != null) return ResponseEntity.status(denied).build();
        UserTarea updatedUserTarea = userTareaService.updateUserTarea(id, userTareaDetails);
        return ResponseEntity.ok(updatedUserTarea);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteUserTarea(@PathVariable Long id,
                                             @RequestHeader(value = "X-User-Code", required = false) String callerCode) {
        HttpStatus denied = denial(id, callerCode);
        if (denied != null) return ResponseEntity.status(denied).build();
        try {
            userTareaService.deleteUserTarea(id);
            return ResponseEntity.noContent().build();
        } catch (RuntimeException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @DeleteMapping("/by-user/{userCode}")
    public ResponseEntity<?> deleteAllByUserCode(@PathVariable String userCode) {
        userTareaService.deleteAllByUserCode(userCode);
        return ResponseEntity.noContent().build();
    }
}
