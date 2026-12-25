package com.finora.infrastructure.web.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank(message = "Informe seu nome.")
        @Size(min = 2, max = 100, message = "O nome deve ter entre 2 e 100 caracteres.")
        String name,

        @NotBlank(message = "Informe um e-mail válido.")
        @Email(message = "Informe um e-mail válido.")
        @Pattern(
                regexp = "^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$",
                message = "Informe um e-mail válido."
        )
        @Size(max = 255, message = "O e-mail deve ter no máximo 255 caracteres.")
        String email,

        @NotBlank(message = "Informe uma senha.")
        @Size(min = 8, max = 72, message = "A senha deve ter entre 8 e 72 caracteres.")
        @MaxUtf8Bytes(value = 72, message = "A senha deve ter no máximo 72 bytes UTF-8.")
        @Pattern(
                regexp = "^(?=.*[A-Za-z])(?=.*\\d).+$",
                message = "A senha deve conter pelo menos uma letra e um número."
        )
        String password
) {

    @Override
    public String toString() {
        return "RegisterRequest[name=" + name + ", email=[REDACTED], password=[REDACTED]]";
    }
}
