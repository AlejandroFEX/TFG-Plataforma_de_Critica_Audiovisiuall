package es.udc.fic.fictionary.user.dto;

import jakarta.validation.constraints.NotBlank;

/** Confirmación de borrado de cuenta: exige la contraseña actual. */
public record DeleteAccountRequest(@NotBlank String password) {}
