package com.example.bdMetro.controller;

import com.example.bdMetro.entity.Cliente;
import com.example.bdMetro.entity.Empresa;
import com.example.bdMetro.entity.Presupuesto;
import com.example.bdMetro.services.ClienteService;
import com.example.bdMetro.services.EmpresaService;
import com.example.bdMetro.services.EmpresaVerificacionService;
import com.example.bdMetro.services.PresupuestoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class EmpresaClienteOwnershipTest {

    private final EmpresaService empresas = mock(EmpresaService.class);
    private final ClienteService clientes = mock(ClienteService.class);
    private final PresupuestoService presupuestos = mock(PresupuestoService.class);
    private final EmpresaVerificacionService verificaciones = mock(EmpresaVerificacionService.class);
    private final EmpresaClienteController controller = new EmpresaClienteController();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "empresaService", empresas);
        ReflectionTestUtils.setField(controller, "clienteService", clientes);
        ReflectionTestUtils.setField(controller, "presupuestoService", presupuestos);
        ReflectionTestUtils.setField(controller, "verificacionService", verificaciones);

        Empresa empresa = new Empresa();
        empresa.setUserCode("ABC123");
        Cliente cliente = new Cliente();
        cliente.setUserCode("ABC123");
        Presupuesto presupuesto = new Presupuesto();
        presupuesto.setUserCode("ABC123");
        when(empresas.getEmpresaById(anyLong())).thenReturn(Optional.of(empresa));
        when(clientes.getClienteById(anyLong())).thenReturn(Optional.of(cliente));
        when(clientes.getClientesByEmpresaId(anyLong())).thenReturn(List.of(cliente));
        when(presupuestos.getPresupuestoById(anyLong())).thenReturn(presupuesto);
        when(presupuestos.getPresupuestosByClienteId(anyLong())).thenReturn(List.of(presupuesto));
        when(verificaciones.getLatest(any())).thenReturn(Optional.empty());
    }

    private int[] reads(String code) {
        return new int[] {
                controller.getEmpresaById(1L, code).getStatusCode().value(),
                controller.getClienteById(1L, code).getStatusCode().value(),
                controller.getClientesByEmpresaId(1L, code).getStatusCode().value(),
                controller.getPresupuestosByClienteId(1L, code).getStatusCode().value(),
                controller.getPresupuestoById(1L, code).getStatusCode().value()
        };
    }

    @Test
    void ownerReadsItsOwnData() {
        for (int status : reads("abc123")) assertEquals(200, status);
    }

    @Test
    void othersAndAnonymousGetNotFound() {
        for (String code : new String[] {null, "", "OTRO99"}) {
            for (int status : reads(code)) assertEquals(404, status, "codigo " + code);
        }
    }

    @Test
    void onlyOwnerChangesBudgetTasks() {
        assertEquals(404, controller.addTareaToPresupuesto(1L, 2L, "OTRO99").getStatusCode().value());
        assertEquals(404, controller.removeTareaFromPresupuesto(1L, 2L, null).getStatusCode().value());
        verify(presupuestos, never()).addTareaToPresupuesto(anyLong(), anyLong());
        verify(presupuestos, never()).removeTareaFromPresupuesto(anyLong(), anyLong());
        assertEquals(200, controller.addTareaToPresupuesto(1L, 2L, "ABC123").getStatusCode().value());
    }

    @Test
    void createIgnoresIncomingId() {
        Empresa empresa = new Empresa();
        empresa.setId(7L);
        empresa.setName("x");
        empresa.setUserCode("OTRO99");
        Cliente cliente = new Cliente();
        cliente.setId(7L);
        Presupuesto presupuesto = new Presupuesto();
        presupuesto.setId(7L);

        controller.postEmpresa(empresa);
        controller.saveCliente(cliente);
        controller.savePresupuesto(presupuesto);

        assertNull(empresa.getId());
        assertNull(cliente.getId());
        assertNull(presupuesto.getId());
    }
}
