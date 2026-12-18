package com.example.bdMetro.services;

import com.example.bdMetro.entity.OwnerAccount;
import com.example.bdMetro.repository.OwnerAccountRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class OwnerAccountService {

    public static class WrongPasswordException extends RuntimeException {}

    private static final String ACCOUNT_ID = "owner";
    private static final int MIN_PASSWORD = 8;
    private static final int MAX_PASSWORD_BYTES = 72;

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final OwnerAccountRepository repository;
    private final String envUser;
    private final String envPassword;

    public OwnerAccountService(OwnerAccountRepository repository,
                               @Value("${owner.user:}") String envUser,
                               @Value("${owner.password:}") String envPassword) {
        this.repository = repository;
        this.envUser = envUser;
        this.envPassword = envPassword;
    }

    public boolean isConfigured() {
        return repository.findById(ACCOUNT_ID).isPresent() || (!envUser.isBlank() && !envPassword.isBlank());
    }

    public String username() {
        return repository.findById(ACCOUNT_ID).map(OwnerAccount::getUsername).orElse(envUser);
    }

    public boolean matches(String username, String password) {
        if (username == null || password == null || !isConfigured()) return false;
        boolean userOk = same(username(), username);
        return passwordMatches(password) && userOk;
    }

    public void update(String currentPassword, String newUsername, String newPassword) {
        if (currentPassword == null || !passwordMatches(currentPassword)) throw new WrongPasswordException();

        String username = newUsername == null || newUsername.isBlank() ? username() : newUsername.trim();
        boolean changesPassword = newPassword != null && !newPassword.isEmpty();
        String password = changesPassword ? newPassword : currentPassword;

        if (username.length() < 3 || username.length() > 100) {
            throw new IllegalArgumentException("El usuario debe tener entre 3 y 100 caracteres");
        }
        if (changesPassword && !isStrong(password)) {
            throw new IllegalArgumentException("La contraseña nueva necesita al menos " + MIN_PASSWORD
                    + " caracteres, una mayúscula, un número y un carácter especial");
        }
        if (bytes(password).length > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException("La contraseña es demasiado larga");
        }

        OwnerAccount account = repository.findById(ACCOUNT_ID).orElseGet(OwnerAccount::new);
        account.setId(ACCOUNT_ID);
        account.setUsername(username);
        account.setPassword(encoder.encode(password));
        account.setUpdatedAt(LocalDateTime.now());
        repository.save(account);
    }

    /** Con registro en la base de datos las variables de entorno dejan de valer; borrarlo las reactiva. */
    private boolean passwordMatches(String raw) {
        Optional<OwnerAccount> account = repository.findById(ACCOUNT_ID);
        if (account.isPresent()) {
            return bytes(raw).length <= MAX_PASSWORD_BYTES && encoder.matches(raw, account.get().getPassword());
        }
        return !envPassword.isBlank() && same(envPassword, raw);
    }

    private static boolean isStrong(String password) {
        return password.codePointCount(0, password.length()) >= MIN_PASSWORD
                && password.codePoints().anyMatch(Character::isUpperCase)
                && password.codePoints().anyMatch(Character::isDigit)
                && password.codePoints().anyMatch(c -> !Character.isLetterOrDigit(c) && !Character.isWhitespace(c));
    }

    private static boolean same(String a, String b) {
        return MessageDigest.isEqual(bytes(a), bytes(b));
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }
}
