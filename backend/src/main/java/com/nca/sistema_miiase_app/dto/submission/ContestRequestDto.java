package com.nca.sistema_miiase_app.dto.submission;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Justification written by the author when contesting a rejection. */
public record ContestRequestDto(@NotBlank(message = "Escreva a justificativa da contestação.")
        @Size(max = 2000, message = "A justificativa pode ter até 2000 caracteres.") String reason) { }
