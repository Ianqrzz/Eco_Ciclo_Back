package br.com.ifba.usuario.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Confere se o código de recuperação recebido por e-mail ainda é válido (não o consome). */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class ValidarCodigoRecuperacaoDto {

    @Email
    @NotBlank
    @JsonProperty("email")
    private String email;

    @NotBlank
    @Pattern(regexp = "^[0-9]{6}$", message = "O código deve ter 6 dígitos.")
    @JsonProperty("codigo")
    private String codigo;
}
