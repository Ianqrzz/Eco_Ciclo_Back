package br.com.ifba.usuario.entity;

import br.com.ifba.infraestructure.PersistenceEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Código de 6 dígitos enviado por e-mail para recuperar a senha.
 * Só o hash do código é guardado, nunca o código em texto puro.
 */
@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
public class TokenRecuperacaoSenha extends PersistenceEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario;

    @Column(nullable = false)
    private String codigoHash;

    @Column(nullable = false)
    private LocalDateTime criadoEm;

    @Column(nullable = false)
    private LocalDateTime expiraEm;

    /** Preenchido quando o código é usado, invalidado por um novo pedido ou esgota as tentativas. */
    private LocalDateTime usadoEm;

    private int tentativas;

    public boolean isAtivo() {
        return usadoEm == null;
    }
}
