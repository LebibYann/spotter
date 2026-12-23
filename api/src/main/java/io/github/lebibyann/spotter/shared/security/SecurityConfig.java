package io.github.lebibyann.spotter.shared.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Stateless bearer-token security (D24). The API signs its own tokens and verifies them as an
 * OAuth2 resource server. Every route needs a token except the public ones listed here.
 */
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
class SecurityConfig implements WebMvcConfigurer {

	private static final String AUTH_ROUTES = "/api/v1/auth/";
	private static final String[] PUBLIC_ROUTES = {
		"/actuator/health", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
		AUTH_ROUTES + "**",
		// Today's date in the API's zone (D44) is public knowledge, and the journey reads it before it signs in.
		"/api/v1/today",
	};

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		var authorities = new JwtAuthenticationConverter();
		authorities.setJwtGrantedAuthoritiesConverter(jwt -> List.of(
			new SimpleGrantedAuthority("ROLE_" + jwt.getClaimAsString(TokenIssuer.ROLE_CLAIM))));
		var bearer = new DefaultBearerTokenResolver();
		return http
			// Only the refresh cookie (D43) is a cookie, and it is SameSite=Strict and sent to the auth routes
			// alone: a request another site starts never carries it. Every other route needs a bearer token,
			// which a browser never adds by itself.
			.csrf(csrf -> csrf.disable())
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(routes -> routes
				.requestMatchers(PUBLIC_ROUTES).permitAll()
				.anyRequest().authenticated())
			.oauth2ResourceServer(server -> server
				// The auth routes ignore a bearer token, so a stale one cannot block the refresh that replaces it.
				.bearerTokenResolver(request -> request.getRequestURI().startsWith(AUTH_ROUTES) ? null : bearer.resolve(request))
				.jwt(jwt -> jwt.jwtAuthenticationConverter(authorities)))
			.build();
	}

	@Bean
	JwtEncoder jwtEncoder(JwtProperties properties) {
		return new NimbusJwtEncoder(new ImmutableSecret<>(key(properties)));
	}

	@Bean
	JwtDecoder jwtDecoder(JwtProperties properties) {
		return NimbusJwtDecoder.withSecretKey(key(properties)).macAlgorithm(MacAlgorithm.HS256).build();
	}

	@Bean
	TokenIssuer tokenIssuer(JwtEncoder encoder, JwtProperties properties, Clock clock) {
		return new TokenIssuer(encoder, properties.lifetime(), clock);
	}

	@Override
	public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
		resolvers.add(new CurrentUserResolver());
	}

	private static SecretKey key(JwtProperties properties) {
		return new SecretKeySpec(properties.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
	}

	private static final class CurrentUserResolver implements HandlerMethodArgumentResolver {

		@Override
		public boolean supportsParameter(MethodParameter parameter) {
			return parameter.getParameterType() == CurrentUser.class;
		}

		@Override
		public CurrentUser resolveArgument(MethodParameter parameter, ModelAndViewContainer container,
				NativeWebRequest request, WebDataBinderFactory binders) {
			// Only reached on an authenticated route, so the token is there.
			var token = (JwtAuthenticationToken) SecurityContextHolder.getContext().getAuthentication();
			var jwt = token.getToken();
			return new CurrentUser(UUID.fromString(jwt.getSubject()),
				Role.valueOf(jwt.getClaimAsString(TokenIssuer.ROLE_CLAIM)));
		}

	}

}
