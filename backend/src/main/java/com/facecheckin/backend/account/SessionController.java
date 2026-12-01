package com.facecheckin.backend.account;

import java.net.URI;
import java.time.Duration;

import com.facecheckin.backend.api.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.cors.CorsUtils;

@RestController
@RequestMapping("/api/v1/sessions")
class SessionController {

    private final SessionService sessions;

    SessionController(SessionService sessions) {
        this.sessions = sessions;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<SessionResponse> login(@RequestBody LoginBody body, HttpServletRequest request) {
        requireSameOrigin(request);
        var user = sessions.login(body.studentNo(), body.password(), request);
        return ResponseEntity.created(URI.create("/api/v1/sessions/current"))
                .cacheControl(CacheControl.noStore()).body(new SessionResponse(user));
    }

    @GetMapping("/current")
    ResponseEntity<SessionResponse> current(HttpServletRequest request) {
        var user = sessions.requireAccount(request).toResponse();
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(new SessionResponse(user));
    }

    @DeleteMapping("/current")
    ResponseEntity<Void> logout(HttpServletRequest request) {
        requireSameOrigin(request);
        sessions.logout(request);
        var config = request.getServletContext().getSessionCookieConfig();
        ResponseCookie expired = ResponseCookie.from(config.getName(), "")
                .maxAge(Duration.ZERO).path(config.getPath()).secure(config.isSecure())
                .httpOnly(config.isHttpOnly()).sameSite("Lax").build();
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore())
                .header(HttpHeaders.SET_COOKIE, expired.toString()).build();
    }

    private static void requireSameOrigin(HttpServletRequest request) {
        if (CorsUtils.isCorsRequest(request)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "请从本站操作账号。", null);
        }
    }

    record LoginBody(String studentNo, String password) {}

    record SessionResponse(UserResponse user) {}
}
