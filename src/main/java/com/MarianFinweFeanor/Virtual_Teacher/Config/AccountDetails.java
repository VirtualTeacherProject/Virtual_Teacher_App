package com.MarianFinweFeanor.Virtual_Teacher.Config;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.Collection;

/**
 * The logged-in account. Spring Security clears the password after the login, so this keeps the
 * stored hash: CurrentAccountFilter uses it to notice a changed password (audit issue 26).
 */
class AccountDetails extends User {

    private final String passwordHash;

    AccountDetails(String email, String passwordHash, boolean enabled, boolean accountNonLocked,
                   Collection<? extends GrantedAuthority> authorities) {
        super(email, passwordHash, enabled, true, true, accountNonLocked, authorities);
        this.passwordHash = passwordHash;
    }

    boolean hasSamePasswordAs(AccountDetails other) {
        return passwordHash.equals(other.passwordHash);
    }
}
