package com.jouletracker.platform.iam.infrastructure.security.configuration;

import com.jouletracker.platform.iam.infrastructure.security.entrypoint.BearerAccessDeniedHandler;
import com.jouletracker.platform.iam.infrastructure.security.entrypoint.BearerAuthenticationEntryPoint;
import com.jouletracker.platform.iam.infrastructure.security.filter.JwtAuthenticationFilter;
import com.jouletracker.platform.shared.infrastructure.configuration.ApplicationProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
@DisplayName("SecurityConfiguration CORS Policy Tests")
class SecurityConfigurationCorsTest {

    @Mock
    private JwtAuthenticationFilter jwtAuthenticationFilter;

    @Mock
    private BearerAuthenticationEntryPoint authenticationEntryPoint;

    @Mock
    private BearerAccessDeniedHandler accessDeniedHandler;

    @Test
    @DisplayName("Should allow Render production frontend and localhost:4200 with required HTTP methods and headers")
    void shouldAllowProductionAndLocalFrontendOrigins() {
        var applicationProperties = new ApplicationProperties();
        applicationProperties.setFrontendUrl("https://jouletracker-front.onrender.com");

        var securityConfiguration = new SecurityConfiguration(
                jwtAuthenticationFilter,
                authenticationEntryPoint,
                accessDeniedHandler,
                applicationProperties
        );

        CorsConfiguration cors = securityConfiguration.corsConfigurationSource()
                .getCorsConfiguration(new MockHttpServletRequest("OPTIONS", "/api/v1/authentication/sign-in"));

        assertThat(cors).isNotNull();
        assertThat(cors.getAllowedOrigins())
                .contains("https://jouletracker-front.onrender.com", "http://localhost:4200");
        assertThat(cors.getAllowedMethods())
                .contains("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
        assertThat(cors.getAllowedHeaders())
                .contains("Authorization", "Content-Type");
    }
}
