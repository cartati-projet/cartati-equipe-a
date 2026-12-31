package com.bankati.merchant.security;

import java.util.UUID;

import com.bankati.merchant.domain.Role;

/** Utilisateur identifié par son JWT : identifiant du socle et rôle. */
public record AuthenticatedUser(UUID userId, Role role) {

    public boolean isStaff() {
        return role == Role.AGENT || role == Role.ADMIN;
    }
}
