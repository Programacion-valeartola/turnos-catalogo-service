package com.valeartola.catalogo.infrastructure.web;

import com.valeartola.catalogo.infrastructure.security.JwtTestTokens;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Protección de la búsqueda de profesionales y validación de sus filtros por HTTP.
 * Los resultados de cada filtro se prueban en SearchProfessionalsUseCaseImplTest.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"catalog.sync.on-startup=false", "catalog.sync.kafka-enabled=false"})
class ProfessionalSearchSecurityTest {

    record Response(int status, String body) {
    }

    @Value("${local.server.port}")
    private int port;

    @Value("${jwt.secret}")
    private String jwtSecret;

    /** Token de un usuario final, como el que emite turnos al iniciar sesión. */
    private String userToken() {
        Instant now = Instant.now();
        return JwtTestTokens.create(jwtSecret, "vale", "ROLE_USER", now, now.plus(Duration.ofHours(1)));
    }

    private Response get(String path, String token) {
        var request = RestClient.create("http://localhost:" + port).get().uri(path);
        if (token != null) {
            request = request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return request.exchange((req, res) -> new Response(res.getStatusCode().value(),
                new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8)));
    }

    @Test
    void conTokenDeUsuarioLaBusquedaResponde200() {
        Response response = get("/api/professionals?enabled=true", userToken());

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.body()).startsWith("[");
    }

    @Test
    void sinTokenLaBusquedaResponde401() {
        assertThat(get("/api/professionals", null).status()).isEqualTo(401);
    }

    @Test
    void conTokenFirmadoConOtraClaveResponde401() {
        Instant now = Instant.now();
        // Otra clave válida (en Base64, como JWT_SECRET), distinta de la del servicio
        String otherSecret = Base64.getEncoder()
                .encodeToString("otra-clave-de-prueba-de-al-menos-32-bytes".getBytes(StandardCharsets.UTF_8));
        String forged = JwtTestTokens.create(otherSecret, "vale", "ROLE_USER", now, now.plus(Duration.ofHours(1)));

        assertThat(get("/api/professionals", forged).status()).isEqualTo(401);
    }

    @Test
    void conTokenVencidoResponde401() {
        Instant now = Instant.now();
        String expired = JwtTestTokens.create(jwtSecret, "vale", "ROLE_USER",
                now.minus(Duration.ofHours(2)), now.minus(Duration.ofHours(1)));

        assertThat(get("/api/professionals", expired).status()).isEqualTo(401);
    }

    @Test
    void elEstadoDeLaSincronizacionTambienExigeToken() {
        assertThat(get("/api/catalog/sync-status", null).status()).isEqualTo(401);
    }

    @Test
    void horaSinDiaResponde400ConCode() {
        Response response = get("/api/professionals?time=10:00", userToken());

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body()).contains("INVALID_SEARCH_CRITERIA");
    }

    @Test
    void unDiaInvalidoResponde400ConCode() {
        Response response = get("/api/professionals?dayOfWeek=LUNES", userToken());

        assertThat(response.status()).isEqualTo(400);
        assertThat(response.body()).contains("VALIDATION_ERROR");
    }
}