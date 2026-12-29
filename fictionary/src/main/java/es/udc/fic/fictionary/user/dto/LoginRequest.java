package es.udc.fic.fictionary.user.dto;

import com.fasterxml.jackson.annotation.JsonAlias;
import jakarta.validation.constraints.NotBlank;

/**
 * Credenciales de acceso. El identificador puede ser el correo o el nombre de usuario; por
 * compatibilidad se acepta también en los campos JSON "email" y "username".
 */
public record LoginRequest(
        @JsonAlias({"email", "username"}) @NotBlank String identifier,
        @NotBlank String password
) {}
