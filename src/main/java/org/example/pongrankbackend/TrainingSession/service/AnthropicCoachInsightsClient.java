package org.example.pongrankbackend.TrainingSession.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.pongrankbackend.TrainingSession.TrainingSession;
import org.example.pongrankbackend.TrainingSession.dto.CoachInsightsResponseDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Llama a la API de Anthropic (modelo claude-haiku-5-5) para generar los consejos del coach
 * a partir de las métricas numéricas de las últimas sesiones. Solo el backend llama a esta API;
 * la app nunca ve la key. Si falla, supera el timeout, o no hay key configurada, devuelve
 * Optional.empty() y el servicio recurre al motor de reglas (CoachInsightsRuleEngine).
 *
 * No se agregó ninguna librería nueva para esto: usa el cliente HTTP nativo de Java
 * (java.net.http, incluido desde Java 11) y el ObjectMapper de Jackson que Spring Web ya trae.
 */
@Component
public class AnthropicCoachInsightsClient {

    private static final String ENDPOINT = "https://api.anthropic.com/v1/messages";
    private static final String ANTHROPIC_VERSION = "2023-06-01";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();

    @Value("${anthropic.api-key:}")
    private String apiKey;

    @Value("${anthropic.model:claude-haiku-5-5}")
    private String model;

    @Value("${anthropic.timeout-ms:8000}")
    private long timeoutMs;

    public Optional<CoachInsightsResponseDTO> generate(List<TrainingSession> recentSessions) {
        if (apiKey == null || apiKey.isBlank()) {
            return Optional.empty();
        }
        try {
            String prompt = buildPrompt(recentSessions);

            Map<String, Object> requestBody = new LinkedHashMap<>();
            requestBody.put("model", model);
            requestBody.put("max_tokens", 400);
            requestBody.put("messages", List.of(Map.of("role", "user", "content", prompt)));

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(ENDPOINT))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .header("x-api-key", apiKey)
                    .header("anthropic-version", ANTHROPIC_VERSION)
                    .header("content-type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(objectMapper.writeValueAsString(requestBody)))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) {
                return Optional.empty();
            }

            return parseResponse(response.body());
        } catch (Exception e) {
            // Cualquier falla (timeout, red, JSON inesperado) cae al motor de reglas; nunca se propaga al usuario.
            return Optional.empty();
        }
    }

    private String buildPrompt(List<TrainingSession> sessions) throws Exception {
        List<Map<String, Object>> metrics = new ArrayList<>();
        for (TrainingSession session : sessions) {
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("date", session.getCreatedAt().toString());
            entry.put("postureScore", session.getPostureScore());
            entry.put("kneeFlexionAngle", session.getKneeFlexionAngle());
            entry.put("shoulderRotationAngle", session.getShoulderRotationAngle());
            entry.put("swingVelocityMax", session.getSwingVelocityMax());
            metrics.add(entry);
        }
        String metricsJson = objectMapper.writeValueAsString(metrics);

        return "Eres un entrenador de tenis de mesa. Con estas métricas de las últimas sesiones de postura del "
                + "jugador, escribe un resumen de una frase y exactamente 3 consejos prácticos y breves (máximo 20 "
                + "palabras cada uno). Habla de tú, en tono motivador, sin culpar. Destaca lo que mejoró y una cosa "
                + "a trabajar. No inventes datos que no estén en las métricas. Responde solo con un JSON válido, sin "
                + "texto adicional, con las claves \"summary\" (string), \"tips\" (array de exactamente 3 strings) y "
                + "\"focusArea\" (string). Métricas: " + metricsJson;
    }

    private Optional<CoachInsightsResponseDTO> parseResponse(String body) throws Exception {
        JsonNode root = objectMapper.readTree(body);
        JsonNode contentArray = root.path("content");
        if (!contentArray.isArray() || contentArray.isEmpty()) {
            return Optional.empty();
        }
        String text = contentArray.get(0).path("text").asText();
        JsonNode parsed = objectMapper.readTree(text);

        List<String> tips = new ArrayList<>();
        parsed.path("tips").forEach(node -> tips.add(node.asText()));
        if (tips.size() != 3) {
            return Optional.empty();
        }

        return Optional.of(CoachInsightsResponseDTO.builder()
                .summary(parsed.path("summary").asText())
                .tips(tips)
                .focusArea(parsed.path("focusArea").asText(null))
                .generatedBy("ai")
                .build());
    }
}
