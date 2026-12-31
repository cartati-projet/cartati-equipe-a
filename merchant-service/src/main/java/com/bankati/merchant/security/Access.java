package com.bankati.merchant.security;

import org.springframework.stereotype.Component;

import com.bankati.merchant.domain.Role;
import com.bankati.merchant.exception.Errors;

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
