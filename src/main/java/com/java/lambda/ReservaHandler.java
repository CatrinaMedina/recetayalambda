
package com.java.lambda;

import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.SQSEvent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

public class ReservaHandler implements RequestHandler<SQSEvent, Void> {

    private static final ObjectMapper mapper = new ObjectMapper();

    private static final HttpClient cliente = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .build();

    private static final CircuitBreaker circuitBreaker =
        CircuitBreaker.of("inventario",
            CircuitBreakerConfig.custom()
                .failureRateThreshold(50)
                .slidingWindowSize(3)
                .minimumNumberOfCalls(3)
                .waitDurationInOpenState(Duration.ofSeconds(30))
                .permittedNumberOfCallsInHalfOpenState(1)
                .build());

    @Override
    public Void handleRequest(SQSEvent evento, Context context) {

        for (SQSEvent.SQSMessage mensaje : evento.getRecords()) {

            String trazabilidad = "messageId=" + mensaje.getMessageId();

            String intento = mensaje.getAttributes() == null
                ? "desconocido"
                : mensaje.getAttributes().getOrDefault(
                    "ApproximateReceiveCount", "desconocido");

            try {

                JsonNode datos = mapper.readTree(mensaje.getBody());

                trazabilidad +=
                    ", recetaId=" + datos.path("recetaId").asLong()
                    + ", eventoId=" + datos.path("eventoId").asText()
                    + ", intento=" + intento;

                context.getLogger().log(
                    "Reserva recibida desde SQS: " + trazabilidad + "\n"
                );

                procesar(mensaje.getBody(), datos, context);

                context.getLogger().log(
                    "Procesamiento completado: " + trazabilidad + "\n"
                );

            } catch (Exception e) {

                context.getLogger().log(
                    "Error procesando reserva: " + trazabilidad
                    + ", CircuitBreaker=" + circuitBreaker.getState()
                    + ", error=" + e.getMessage() + "\n"
                );

                throw new RuntimeException(e);
            }
        }

        return null;
    }

    private void procesar(
            String mensaje, JsonNode datos, Context context)
            throws Exception {

        long recetaId = datos.path("recetaId").asLong();

        if (recetaId <= 0) {
            throw new RuntimeException("ID de receta invalido");
        }

        String inventarioUrl = System.getenv("INVENTARIO_URL");
        String recetasUrl = System.getenv("RECETAS_URL");

        HttpResponse<String> receta = enviar(
            "GET",
            recetasUrl + "/recetas/" + recetaId,
            ""
        );

        if (receta.statusCode() != 200) {
            throw new RuntimeException("Receta no disponible");
        }

        String estado = mapper.readTree(receta.body())
            .path("estado").asText();

        if ("RESERVADA".equals(estado)
                || "DISPENSADA".equals(estado)) {

            context.getLogger().log(
                "Reserva ya procesada: recetaId=" + recetaId
                + ", estado=" + estado
                + ". No se repite la operacion.\n"
            );

            return;
        }

        if (!"PENDIENTE_RESERVA".equals(estado)) {
            throw new RuntimeException("Estado de receta invalido");
        }

        HttpResponse<String> reserva =
            circuitBreaker.executeSupplier(() ->
                enviar(
                    "POST",
                    inventarioUrl + "/interno/inventario/reservas",
                    mensaje
                )
            );

        if (reserva.statusCode() != 204) {
            throw new RuntimeException(
                "Reserva no completada: HTTP " + reserva.statusCode()
            );
        }

        HttpResponse<String> confirmacion = enviar(
            "PUT",
            recetasUrl + "/interno/recetas/" + recetaId + "/estado",
            "{\"estado\":\"RESERVADA\"}"
        );

        if (confirmacion.statusCode() != 204) {
            throw new RuntimeException(
                "No se pudo actualizar el estado de la receta"
            );
        }

        context.getLogger().log(
            "Receta reservada: " + recetaId + "\n"
        );
    }

    private HttpResponse<String> enviar(
            String metodo, String url, String cuerpo) {

        try {

            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/json")
                .method(metodo, cuerpo.isEmpty()
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(cuerpo))
                .build();

            HttpResponse<String> respuesta = cliente.send(
                request,
                HttpResponse.BodyHandlers.ofString()
            );

            if (respuesta.statusCode() >= 500) {
                throw new RuntimeException(
                    "Servicio no disponible: " + respuesta.statusCode()
                );
            }

            return respuesta;

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();
            throw new RuntimeException(e);

        } catch (Exception e) {

            throw new RuntimeException(e);
        }
    }
}
