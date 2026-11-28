package org.example.pongrankbackend.TrainingSession.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CoachInsightsResponseDTO {

    private String summary;

    private List<String> tips;

    private String focusArea;

    /** "ai" cuando lo generó el modelo de lenguaje, "rules" cuando se usó el motor de reglas de respaldo. */
    private String generatedBy;

    private LocalDateTime lastSessionAt;
}
