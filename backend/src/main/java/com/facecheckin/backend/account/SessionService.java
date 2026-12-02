package com.facecheckin.backend.account;

import com.facecheckin.backend.api.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class SessionService {

    private static final String USER_ID = SessionService.class.getName() + ".userId";

    private final AccountMapper accounts;
    private final PasswordEncoder passwordEncoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
    private final String missingAccountHash = "{pbkdf2@SpringSecurity_v5_8}"
            + Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8().encode("missing-account");

    SessionService(AccountMapper accounts) {
        this.accounts = accounts;
    }

    UserResponse login(String studentNo, String password, HttpServletRequest request) {
        if (studentNo == null || password == null || !studentNo.matches("[0-9]{1,32}")
                || password.length() > 128 || password.codePointCount(0, password.length()) > 64) {
            throw invalidCredentials();
        }
        var credentials = accounts.findCredentials(studentNo);
        String hash = credentials == null ? missingAccountHash : credentials.passwordHash();
        if (!passwordEncoder.matches(password, hash) || credentials == null) {
            throw invalidCredentials();
        }
        var account = accounts.findAccount(credentials.id());
        if (account == null) {
            throw invalidCredentials();
        }

        if (request.getSession(false) != null) {
            request.changeSessionId();
        }
        request.getSession().setAttribute(USER_ID, account.id());
        return account.toResponse();
    }

    public UserResponse requireUser(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            throw unauthenticated();
        }
        Object value;
        try {
            value = session.getAttribute(USER_ID);
        } catch (IllegalStateException expired) {
            throw unauthenticated();
        }
        if (!(value instanceof String id)) {
            throw unauthenticated();
        }
        var account = accounts.findAccount(id);
        if (account == null) {
            logout(request);
            throw unauthenticated();
        }
        return account.toResponse();
    }

    void logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            try {
                session.invalidate();
            } catch (IllegalStateException expired) {
                // A concurrent logout or timeout has already invalidated the session.
            }
        }
    }

    private static ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "请核对学号和密码。", null);
    }

    private static ApiException unauthenticated() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "请重新登录。", null);
    }
}
