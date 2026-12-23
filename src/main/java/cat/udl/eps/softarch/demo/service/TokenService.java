package cat.udl.eps.softarch.demo.service;

import cat.udl.eps.softarch.demo.domain.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;

/** Exchanges user credentials for a signed access token. */
@Service
public class TokenService {

    private final AuthenticationManager authenticationManager;
    private final JwtEncoder jwtEncoder;
    private final Duration expiration;

    public TokenService(AuthenticationManager authenticationManager, JwtEncoder jwtEncoder,
                        @Value("${pickcar.jwt.expiration:1h}") Duration expiration) {
        this.authenticationManager = authenticationManager;
        this.jwtEncoder = jwtEncoder;
        this.expiration = expiration;
    }

    /** @throws AuthenticationException if the email or the password are not correct */
    public AccessToken login(String email, String password) {
        User user = (User) authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(email, password)).getPrincipal();
        Instant now = Instant.now();
        // The subject is the id, not the email, because the email can change
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(expiration))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new AccessToken(token, "Bearer", expiration.toSeconds());
    }

    /** @param expiresIn seconds until the token expires */
    public record AccessToken(String token, String tokenType, long expiresIn) {}
}
