package com.example.bdMetro.controller;

import com.example.bdMetro.configuration.AdminScopeException;
import com.example.bdMetro.configuration.AdminTokenService;
import com.example.bdMetro.dto.EmpresaVerificacionAdminDto;
import com.example.bdMetro.entity.TareaPersonalizada;
import com.example.bdMetro.services.AdminScopeService;
import com.example.bdMetro.services.EmpresaVerificacionService;
import com.example.bdMetro.services.TareaPersonalizadaService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AdminCountryScopeTest {

    private static AdminTokenService.Claims claims(String role, String pais) {
        return new AdminTokenService.Claims("x", role, pais, Long.MAX_VALUE);
    }

    private final AdminTokenService.Claims ar = claims(AdminTokenService.ROLE_ADMIN, "AR");
    private final AdminTokenService.Claims uy = claims(AdminTokenService.ROLE_ADMIN, "UY");
    private final AdminTokenService.Claims owner = claims(AdminTokenService.ROLE_OWNER, "");

    @Test
    void eachAdminOnlyReachesItsCountry() {
        assertTrue(AdminScopeService.allows(uy, "Uruguay"));
        assertFalse(AdminScopeService.allows(uy, "argentina"));
        assertTrue(AdminScopeService.allows(ar, null));
        assertFalse(AdminScopeService.allows(uy, null));
        assertTrue(AdminScopeService.allows(owner, "Uruguay"));
        assertTrue(AdminScopeService.allows(null, "Uruguay"));
    }

    @Test
    void verificationsOfAnotherCountryAreHiddenAndProtected() {
        EmpresaVerificacionService service = mock(EmpresaVerificacionService.class);
        EmpresaVerificacionAdminDto argentina = new EmpresaVerificacionAdminDto();
        argentina.setEmpresaId(1L);
        EmpresaVerificacionAdminDto uruguay = new EmpresaVerificacionAdminDto();
        uruguay.setEmpresaId(2L);
        when(service.getAllAdmin()).thenReturn(List.of(argentina, uruguay));
        when(service.resolveCountryForEmpresa(1L)).thenReturn("AR");
        when(service.resolveCountryForEmpresa(2L)).thenReturn("UY");
        when(service.resolveCountryForVerificacion(9L)).thenReturn(Optional.of("UY"));
        AdminPanelController controller = new AdminPanelController();
        ReflectionTestUtils.setField(controller, "verificacionService", service);

        assertEquals(List.of(argentina), controller.getVerificaciones(ar).getBody());
        assertEquals(List.of(uruguay), controller.getVerificaciones(uy).getBody());
        assertEquals(2, controller.getVerificaciones(owner).getBody().size());
        assertThrows(AdminScopeException.class, () -> controller.eliminarVerificacion(9L, ar));
        verify(service, never()).eliminarVerificacion(9L);
        assertEquals(204, controller.eliminarVerificacion(9L, uy).getStatusCode().value());
    }

    @Test
    void customTasksOnlyChangeForTheirOwner() {
        TareaPersonalizadaService service = mock(TareaPersonalizadaService.class);
        TareaPersonalizada tarea = new TareaPersonalizada();
        tarea.setUserCode("ABC123");
        when(service.getById(1L)).thenReturn(Optional.of(tarea));
        TareaPersonalizadaController controller = new TareaPersonalizadaController();
        ReflectionTestUtils.setField(controller, "service", service);

        assertEquals(401, controller.delete(1L, null).getStatusCode().value());
        assertEquals(404, controller.delete(1L, "OTRO99").getStatusCode().value());
        verify(service, never()).delete(1L);
        assertEquals(204, controller.delete(1L, "abc123").getStatusCode().value());
    }
}
