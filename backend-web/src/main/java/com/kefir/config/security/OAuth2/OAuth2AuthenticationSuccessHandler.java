package com.kefir.config.security.OAuth2;

import com.kefir.config.security.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

@Slf4j
@Component
public class OAuth2AuthenticationSuccessHandler implements AuthenticationSuccessHandler {

  private final AuthService authService;
  private final String redirectUri;

  public OAuth2AuthenticationSuccessHandler(
      AuthService authService,
      @Value("${app.oauth2.redirect-uri:http://localhost:5173/oauth2/callback}")
          String redirectUri) {
    this.authService = authService;
    this.redirectUri = redirectUri;
  }

  @Override
  public void onAuthenticationSuccess(
      @NonNull HttpServletRequest request,
      @NonNull HttpServletResponse response,
      @NonNull Authentication authentication)
      throws IOException {

    final String token = authService.loginAsDemo().accessToken();
    final String displayName = resolveDisplayName(authentication);

    HttpSession session = request.getSession(false);
    if (session != null) {
      session.invalidate();
    }
    SecurityContextHolder.clearContext();

    final String targetUrl =
        UriComponentsBuilder.fromUriString(redirectUri)
            .fragment("token=" + token + "&name=" + urlEncode(displayName))
            .build()
            .toUriString();

    if (log.isDebugEnabled()) {
      log.debug(
          "OAuth2 login '{}' resolved display name '{}' for demo operator; redirecting to frontend"
              + " callback",
          authentication.getName(),
          displayName);
    }

    response.sendRedirect(targetUrl);
  }

  private String resolveDisplayName(Authentication authentication) {
    if (authentication.getPrincipal() instanceof OAuth2User oauth2User) {
      String name = oauth2User.getAttribute("name");
      if (name != null && !name.isBlank()) {
        return name;
      }
      String login = oauth2User.getAttribute("login");
      if (login != null && !login.isBlank()) {
        return login;
      }
      String email = oauth2User.getAttribute("email");
      if (email != null && !email.isBlank()) {
        return email;
      }
    }
    return authentication.getName();
  }

  private String urlEncode(String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
