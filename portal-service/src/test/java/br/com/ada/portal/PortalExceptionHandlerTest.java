package br.com.ada.portal;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;

class PortalExceptionHandlerTest {
    private final PortalExceptionHandler handler = new PortalExceptionHandler();

    @Test
    void preservesUpstreamHttpStatus() {
        HttpClientErrorException upstream = HttpClientErrorException.create(
                HttpStatus.BAD_GATEWAY, "Bad Gateway", HttpHeaders.EMPTY, new byte[0], StandardCharsets.UTF_8);

        var response = handler.handleUpstreamResponse(upstream);

        assertEquals(HttpStatus.BAD_GATEWAY, response.getStatusCode());
        assertEquals("A chamada ao microserviço falhou com HTTP 502", response.getBody().message());
    }

    @Test
    void mapsConnectionFailureToServiceUnavailable() {
        var response = handler.handleUpstreamUnavailable(new ResourceAccessException("connection refused"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals("Um microserviço está indisponível no momento.", response.getBody().message());
    }
}
