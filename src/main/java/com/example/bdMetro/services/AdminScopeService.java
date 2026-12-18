package com.example.bdMetro.services;

import com.example.bdMetro.configuration.AdminScopeException;
import com.example.bdMetro.configuration.AdminTokenService;
import com.example.bdMetro.util.CountryCatalog;

public final class AdminScopeService {

    private AdminScopeService() {
    }

    // claims es null en modo observe/off: ahí no se restringe
    public static boolean isRestricted(AdminTokenService.Claims claims) {
        return claims != null && AdminTokenService.ROLE_ADMIN.equals(claims.role());
    }

    public static boolean allows(AdminTokenService.Claims claims, String pais) {
        if (!isRestricted(claims)) return true;
        // Los registros sin país pertenecen a Argentina
        String target = pais == null || pais.isBlank() ? "AR" : CountryCatalog.normalizeCode(pais);
        return target.equals(CountryCatalog.normalizeCode(claims.pais()));
    }

    public static void require(AdminTokenService.Claims claims, String pais) {
        if (!allows(claims, pais)) throw new AdminScopeException();
    }
}
