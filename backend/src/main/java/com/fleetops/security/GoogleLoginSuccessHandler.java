package com.fleetops.security;

import com.fleetops.model.User;
import com.fleetops.repository.InMemoryDataStore;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
public class GoogleLoginSuccessHandler implements AuthenticationSuccessHandler {
    private final InMemoryDataStore dataStore;
    private final JwtUtil jwtUtil;

    @Value("${fleetops.frontend-url:http://localhost:5173}")
    private String frontendUrl;

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        OAuth2User googleUser = (OAuth2User) authentication.getPrincipal();
        String email = googleUser.getAttribute("email");
        Boolean verified = googleUser.getAttribute("email_verified");
        User user = email == null || !Boolean.TRUE.equals(verified)
                ? null : dataStore.findUserByEmail(email).orElse(null);
        if (user == null || !user.isActive()) {
            response.sendRedirect(frontendUrl + "/login?googleError=account");
            return;
        }
        user.setLastLogin(java.time.LocalDateTime.now());
        dataStore.saveUser(user);
        String token = UriUtils.encodeQueryParam(jwtUtil.generateToken(user), StandardCharsets.UTF_8);
        response.sendRedirect(frontendUrl + "/auth/callback?token=" + token);
    }
}
