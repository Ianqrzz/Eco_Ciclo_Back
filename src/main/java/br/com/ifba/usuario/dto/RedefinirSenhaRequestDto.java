package br.com.ifba.usuario.dto;

import br.com.ifba.infraestructure.ValidPassword;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Troca a senha usando o código de recuperação; o código é consumido nesta chamada. */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class RedefinirSenhaRequestDto {

    @Email
    @NotBlank
    @JsonProperty("email")
    private String email;

    @NotBlank
    @Pattern(regexp = "^[0-9]{6}$", message = "O código deve ter 6 dígitos.")
    @JsonProperty("codigo")
    private String codigo;

    @NotBlank
    @ValidPassword
    @JsonProperty("novaSenha")
    private String novaSenha;
}
