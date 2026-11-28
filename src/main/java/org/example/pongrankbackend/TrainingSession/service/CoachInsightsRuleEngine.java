package org.example.pongrankbackend.TrainingSession.service;

import org.example.pongrankbackend.TrainingSession.TrainingSession;
import org.example.pongrankbackend.TrainingSession.dto.CoachInsightsResponseDTO;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/**
 * Genera los consejos del coach por reglas simples, sin IA. Es el fallback que se usa
 * cuando la llamada al modelo de lenguaje falla, tarda más del timeout, o no hay API key
 * configurada. La app nunca se queda sin consejos: siempre hay respuesta de aquí o de la IA.
 */
@Component
public class CoachInsightsRuleEngine {

    public CoachInsightsResponseDTO generate(List<TrainingSession> recentSessions) {
        TrainingSession latest = recentSessions.get(0);
        List<TrainingSession> previous = recentSessions.size() > 1
                ? recentSessions.subList(1, recentSessions.size())
                : List.of();

        double avgPreviousPosture = previous.isEmpty()
                ? latest.getPostureScore()
                : previous.stream().mapToDouble(TrainingSession::getPostureScore).average().orElse(latest.getPostureScore());

        String trend = latest.getPostureScore() > avgPreviousPosture ? "mejoró"
                : latest.getPostureScore() < avgPreviousPosture ? "bajó"
                : "se mantuvo";

        boolean kneeDeclining = isDeclining(recentSessions, TrainingSession::getKneeFlexionAngle);
        boolean shoulderDeclining = isDeclining(recentSessions, TrainingSession::getShoulderRotationAngle);

        List<String> tips = new ArrayList<>();
        tips.add("Tu postura general " + trend + " frente a tus sesiones anteriores, sigue entrenando con Coach.");
        tips.add(kneeDeclining
                ? "Tu flexión de rodilla bajó en tus últimas sesiones: flexiona más las piernas al golpear."
                : "Mantén la flexión de rodilla que mostraste en tus últimas sesiones.");
        tips.add(shoulderDeclining
                ? "Tu rotación de hombro bajó: gira más el torso en el swing para ganar potencia."
                : "Tu rotación de hombro se mantiene sólida, sigue practicando el mismo movimiento.");

        return CoachInsightsResponseDTO.builder()
                .summary("Tu postura " + trend + " en tus últimas " + recentSessions.size() + " sesiones con Coach.")
                .tips(tips)
                .focusArea(kneeDeclining ? "knee_flexion" : shoulderDeclining ? "shoulder_rotation" : "general")
                .generatedBy("rules")
                .build();
    }

    private boolean isDeclining(List<TrainingSession> sessions, Function<TrainingSession, Double> metric) {
        List<TrainingSession> lastThree = sessions.subList(0, Math.min(3, sessions.size()));
        if (lastThree.size() < 2) {
            return false;
        }
        // lastThree viene ordenado de más reciente a más antiguo: "declina" si cada sesión
        // más reciente tiene un valor menor que la sesión anterior en el tiempo.
        for (int i = 0; i < lastThree.size() - 1; i++) {
            Double newer = metric.apply(lastThree.get(i));
            Double older = metric.apply(lastThree.get(i + 1));
            if (newer == null || older == null || newer >= older) {
                return false;
            }
        }
        return true;
    }
}
