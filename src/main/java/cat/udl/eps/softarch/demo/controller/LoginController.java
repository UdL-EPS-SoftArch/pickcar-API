package cat.udl.eps.softarch.demo.controller;

import cat.udl.eps.softarch.demo.service.TokenService;
import cat.udl.eps.softarch.demo.service.TokenService.AccessToken;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Issues the JWT access tokens. Spring Data REST cannot do it: a token is not an entity.
 * <ul>
 *   <li>200 {@code {"token", "tokenType": "Bearer", "expiresIn"}}: send the token in the
 *       {@code Authorization: Bearer} header of the following requests.</li>
 *   <li>400: the email or the password are missing.</li>
 *   <li>401: wrong credentials.</li>
 * </ul>
 */
@RestController
public class LoginController {

    private final TokenService tokenService;

    public LoginController(TokenService tokenService) {
        this.tokenService = tokenService;
    }

    @PostMapping("/login")
    public AccessToken login(@Valid @RequestBody Credentials credentials) {
        return tokenService.login(credentials.email(), credentials.password());
    }

    // Handled here so the 401 has no "WWW-Authenticate: Basic" header, which opens the browser's login dialog
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<Map<String, String>> handleWrongCredentials(AuthenticationException e) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("message", "Bad credentials"));
    }

    // Handled here because the default error page needs authentication: anonymous clients would get a 401
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<Map<String, String>> handleMissingCredentials(Exception e) {
        return ResponseEntity.badRequest().body(Map.of("message", "Email and password are required"));
    }

    public record Credentials(@NotBlank String email, @NotBlank String password) {}
}
