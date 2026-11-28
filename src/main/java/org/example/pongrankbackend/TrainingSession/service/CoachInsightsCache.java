package org.example.pongrankbackend.TrainingSession.service;

import org.example.pongrankbackend.TrainingSession.dto.CoachInsightsResponseDTO;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Cachea los consejos del coach por jugador hasta que registre una sesión nueva,
 * para no gastar llamadas al modelo de lenguaje en cada consulta de Estadísticas.
 * Vive solo en memoria: se reinicia si el backend se reinicia, lo cual es aceptable
 * para este caso de uso (el siguiente "Actualizar" simplemente vuelve a calcular).
 */
@Component
public class CoachInsightsCache {

    private record CacheEntry(Long lastSessionId, CoachInsightsResponseDTO insights) {
    }

    private final Map<Long, CacheEntry> cache = new ConcurrentHashMap<>();

    public Optional<CoachInsightsResponseDTO> get(Long playerId, Long latestSessionId) {
        CacheEntry entry = cache.get(playerId);
        if (entry != null && entry.lastSessionId().equals(latestSessionId)) {
            return Optional.of(entry.insights());
        }
        return Optional.empty();
    }

    public void put(Long playerId, Long latestSessionId, CoachInsightsResponseDTO insights) {
        cache.put(playerId, new CacheEntry(latestSessionId, insights));
    }
}
