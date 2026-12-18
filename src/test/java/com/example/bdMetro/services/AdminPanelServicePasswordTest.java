package com.example.bdMetro.services;

import com.example.bdMetro.entity.AdminPanel;
import com.example.bdMetro.repository.AdminPanelRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AdminPanelServicePasswordTest {

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private AdminPanelRepository repo;
    private AdminPanelService service;
    private AdminPanel admin;

    @BeforeEach
    void setUp() {
        repo = mock(AdminPanelRepository.class);
        service = new AdminPanelService();
        ReflectionTestUtils.setField(service, "adminPanelRepository", repo);
        admin = new AdminPanel();
        admin.setId("ar");
        admin.setUsername("admin_ar");
        admin.setPassword("clave-vieja");
        when(repo.findByUsername("admin_ar")).thenReturn(Optional.of(admin));
        when(repo.findById("ar")).thenReturn(Optional.of(admin));
        when(repo.save(any(AdminPanel.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void plaintextPasswordIsUpgradedToHashOnFirstSuccessfulLogin() {
        assertTrue(service.login("admin_ar", "clave-vieja").isPresent());
        assertTrue(admin.getPassword().startsWith("$2"));
        assertTrue(encoder.matches("clave-vieja", admin.getPassword()));
        assertTrue(service.login("admin_ar", "clave-vieja").isPresent());
    }

    @Test
    void wrongOrNullCredentialsAreRejected() {
        assertTrue(service.login("admin_ar", "mala").isEmpty());
        assertTrue(service.login("admin_ar", null).isEmpty());
        assertTrue(service.login(null, "x").isEmpty());
        assertEquals("clave-vieja", admin.getPassword());
    }

    @Test
    void changingPasswordRequiresCurrentPassword() {
        assertThrows(SecurityException.class, () -> service.update("ar", null, null, "nueva", "incorrecta"));
        assertThrows(SecurityException.class, () -> service.update("ar", null, null, "nueva", null));
        assertTrue(service.update("ar", null, null, "nueva-clave", "clave-vieja").isPresent());
        assertTrue(encoder.matches("nueva-clave", admin.getPassword()));
        assertTrue(service.login("admin_ar", "nueva-clave").isPresent());
        assertTrue(service.login("admin_ar", "clave-vieja").isEmpty());
    }

    @Test
    void changingUsernameRequiresCurrentPasswordButNameDoesNot() {
        assertThrows(SecurityException.class, () -> service.update("ar", null, "otro", null, "x"));
        assertTrue(service.update("ar", "Nuevo Nombre", null, null, null).isPresent());
        assertEquals("Nuevo Nombre", admin.getNombre());
        assertEquals("admin_ar", admin.getUsername());
    }

    @Test
    void emptyNewPasswordKeepsCurrentOne() {
        service.update("ar", null, "admin_ar", "", "clave-vieja");
        assertTrue(service.login("admin_ar", "clave-vieja").isPresent());
    }

    @Test
    void resetPasswordGeneratesUsableTemporaryPassword() {
        String temp = service.resetPassword("ar");
        assertEquals(14, temp.length());
        assertTrue(service.login("admin_ar", temp).isPresent());
        assertTrue(service.login("admin_ar", "clave-vieja").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> service.resetPassword("zz"));
    }
}
