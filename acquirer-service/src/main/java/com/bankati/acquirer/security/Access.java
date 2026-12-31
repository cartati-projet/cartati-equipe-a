package com.bankati.acquirer.security;

import org.springframework.stereotype.Component;

import com.bankati.acquirer.domain.Role;
import com.bankati.acquirer.exception.Errors;

/** Authentifie la requête et vérifie le rôle : seul un commerçant utilise l'acquéreur. */
@Component
public class Access {

    private final JwtVerifier jwt;

    public Access(JwtVerifier jwt) {
        this.jwt = jwt;
    }

    public AuthenticatedUser merchant(String authorizationHeader) {
        AuthenticatedUser user = jwt.authenticate(authorizationHeader);
        if (user.role() != Role.MERCHANT) {
            throw Errors.forbidden();
        }
        return user;
    }
}
