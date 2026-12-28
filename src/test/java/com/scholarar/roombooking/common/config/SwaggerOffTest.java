package com.scholarar.roombooking.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.env.PropertySourcesPropertyResolver;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.scholarar.roombooking.auth.WithAppSecurity;
import com.scholarar.roombooking.room.RoomController;
import com.scholarar.roombooking.room.RoomService;

@WebMvcTest(controllers = RoomController.class, properties = "APP_SWAGGER_ENABLED=false")
@WithAppSecurity
@WithSwagger
@MockitoBean(types = RoomService.class)
class SwaggerOffTest {

    @Autowired
    private MockMvc mvc;

    // Reads only application.yml, so a developer's own .env can't change the answer
    @ParameterizedTest
    @DisplayName("S1. Setting missing -> Swagger is off")
    @ValueSource(strings = {"springdoc.api-docs.enabled", "springdoc.swagger-ui.enabled"})
    void offByDefault(String setting) throws IOException {
        var sources = new MutablePropertySources();
        new YamlPropertySourceLoader().load("yml", new ClassPathResource("application.yml")).forEach(sources::addLast);

        assertThat(new PropertySourcesPropertyResolver(sources).getProperty(setting)).isEqualTo("false");
    }

    @ParameterizedTest
    @DisplayName("S2. Off, no token -> 401")
    @ValueSource(strings = {"/swagger-ui.html", "/swagger-ui/index.html", "/v3/api-docs"})
    void lockedWithoutToken(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @DisplayName("S3. Off, logged-in admin -> 404")
    @ValueSource(strings = {"/swagger-ui.html", "/swagger-ui/index.html", "/v3/api-docs"})
    void missingForAdmin(String path) throws Exception {
        mvc.perform(get(path).with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isNotFound());
    }
}
