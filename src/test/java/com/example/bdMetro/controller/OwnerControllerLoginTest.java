package com.example.bdMetro.controller;

import com.example.bdMetro.configuration.AdminTokenService;
import com.example.bdMetro.entity.OwnerAccount;
import com.example.bdMetro.repository.OwnerAccountRepository;
import com.example.bdMetro.services.OwnerAccountService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OwnerControllerLoginTest {

    private final AtomicReference<OwnerAccount> stored = new AtomicReference<>();

    private OwnerController controller(String envUser, String envPassword) {
        OwnerAccountRepository repository = mock(OwnerAccountRepository.class);
        when(repository.findById(anyString())).thenAnswer(i -> Optional.ofNullable(stored.get()));
        when(repository.save(any(OwnerAccount.class))).thenAnswer(i -> {
            stored.set(i.getArgument(0));
            return i.getArgument(0);
        });
        OwnerController c = new OwnerController();
        ReflectionTestUtils.setField(c, "tokenService", new AdminTokenService("0123456789abcdef0123456789abcdef-test"));
        ReflectionTestUtils.setField(c, "accountService", new OwnerAccountService(repository, envUser, envPassword));
        ReflectionTestUtils.setField(c, "ttlMinutes", 120L);
        return c;
    }

    private int login(OwnerController c, String user, String pass) {
        return c.login(Map.of("username", user, "password", pass)).getStatusCode().value();
    }

    private int change(OwnerController c, String current, String user, String password) {
        Map<String, String> body = new HashMap<>();
        body.put("currentPassword", current);
        body.put("username", user);
        body.put("newPassword", password);
        return c.updateAccount(body).getStatusCode().value();
    }

    @Test
    void environmentCredentialsWorkWhileNothingIsStored() {
        OwnerController c = controller("owner", "MiClave-Inicial");
        assertEquals(200, login(c, "owner", "MiClave-Inicial"));
        assertEquals(401, login(c, "owner", "otra"));
        assertEquals(401, login(c, "otro", "MiClave-Inicial"));
    }

    @Test
    void storedCredentialsReplaceEnvironmentOnes() {
        OwnerController c = controller("owner", "MiClave-Inicial");
        assertEquals(200, change(c, "MiClave-Inicial", "jefe", "OtraClave-Larga-1"));
        assertEquals(200, login(c, "jefe", "OtraClave-Larga-1"));
        assertEquals(401, login(c, "owner", "MiClave-Inicial"));
        assertEquals("jefe", c.account().get("username"));
    }

    @Test
    void deletingTheStoredAccountRestoresEnvironmentCredentials() {
        OwnerController c = controller("owner", "MiClave-Inicial");
        change(c, "MiClave-Inicial", "jefe", "OtraClave-Larga-1");
        stored.set(null);
        assertEquals(200, login(c, "owner", "MiClave-Inicial"));
    }

    @Test
    void usernameCanChangeAloneAndKeepsPassword() {
        OwnerController c = controller("owner", "MiClave-Inicial");
        assertEquals(200, change(c, "MiClave-Inicial", "jefe", ""));
        assertEquals(200, login(c, "jefe", "MiClave-Inicial"));
    }

    @Test
    void rejectsWrongCurrentPasswordAndWeakValues() {
        OwnerController c = controller("owner", "MiClave-Inicial");
        assertEquals(403, change(c, "mala", "jefe", "OtraClave-Larga-1"));
        assertEquals(400, change(c, "MiClave-Inicial", "jefe", "corta"));
        assertEquals(400, change(c, "MiClave-Inicial", "ab", ""));
        assertEquals(400, change(c, "MiClave-Inicial", "jefe", "x".repeat(73)));
        assertEquals(200, login(c, "owner", "MiClave-Inicial"));
    }

    @Test
    void newPasswordNeedsUppercaseNumberAndSymbol() {
        OwnerController c = controller("owner", "MiClave-Inicial");
        for (String weak : new String[] {"Ab1-def", "minuscula-1", "SinNumero-x", "SinSimbolo1", "Con Espacio1"}) {
            assertEquals(400, change(c, "MiClave-Inicial", "jefe", weak), weak);
        }
        assertEquals(200, change(c, "MiClave-Inicial", "jefe", "Abcde-12"));
    }

    @Test
    void notConfiguredReturns503() {
        assertEquals(503, login(controller("", ""), "owner", "x"));
        assertEquals(503, login(controller("owner", ""), "owner", "x"));
    }
}
