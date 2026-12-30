package com.thoeun.agriculture.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.thoeun.agriculture.iot.repository.IotDeviceRepository;
import com.thoeun.agriculture.iot.web.DeviceAuthFilter;
import com.thoeun.agriculture.repository.OrganizationRepository;
import com.thoeun.agriculture.tenancy.TenantFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

/**
 * Access rules (first match wins):
 * <ul>
 *   <li>public: {@code GET /}, register, login, refresh, logout, 2FA verify, passkey sign-in</li>
 *   <li>other {@code /auth/**} (own account, 2FA, passkeys): any authenticated user</li>
 *   <li>everything else under the API: the {@code <resource>:<action>} permission from
 *   {@link PermissionAuthorizationManager}, granted through roles</li>
 * </ul>
 */
@Configuration
@EnableWebSecurity
@EnableConfigurationProperties(AuthProperties.class)
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtTokenProvider jwtTokenProvider;
    private final UserDetailsServiceImpl userDetailsService;
    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final OrganizationRepository organizationRepository;
    private final IotDeviceRepository deviceRepository;
    private final ObjectMapper objectMapper;

    @Value("${api.prefix}")
    private String apiPrefix;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        String auth = apiPrefix + "/auth";
        http
                // Stateless bearer tokens, no cookies: CSRF protection is not needed
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers(HttpMethod.GET, "/").permitAll()
                        .requestMatchers(HttpMethod.POST,
                                auth + "/register", auth + "/login", auth + "/refresh", auth + "/logout",
                                auth + "/2fa/verify", auth + "/passkeys/login/options", auth + "/passkeys/login/verify").permitAll()
                        // Hardware: authenticated by DeviceAuthFilter's X-Device-Key, not a JWT
                        .requestMatchers(apiPrefix + "/device/**").permitAll()
                        .requestMatchers(auth + "/**").authenticated()
                        // Everything else under the API needs the matching "<resource>:<action>" permission
                        .requestMatchers(apiPrefix + "/**").access(new PermissionAuthorizationManager(apiPrefix))
                        .anyRequest().denyAll())
                .addFilterBefore(new JwtAuthenticationFilter(jwtTokenProvider, userDetailsService),
                        UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(new DeviceAuthFilter(deviceRepository, organizationRepository, objectMapper, apiPrefix + "/device/"),
                        JwtAuthenticationFilter.class)
                // Needs the authenticated user, and must run before the request opens a Hibernate session
                .addFilterAfter(new TenantFilter(organizationRepository, objectMapper, apiPrefix), JwtAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }
}
