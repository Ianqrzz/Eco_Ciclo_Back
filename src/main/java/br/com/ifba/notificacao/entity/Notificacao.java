package br.com.ifba.notificacao.entity;

import br.com.ifba.infraestructure.PersistenceEntity;
import br.com.ifba.solicitacao.entity.SolicitacaoColeta;
import br.com.ifba.usuario.entity.Usuario;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

@Entity
@Table(name = "notificacoes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder
public class Notificacao extends PersistenceEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario destinatario;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "solicitacao_id")
    private SolicitacaoColeta solicitacao;

    @Column(nullable = false, length = 150)
    private String titulo;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String mensagem;

    @Column(name = "data_retirada_agendada")
    private LocalDateTime dataRetiradaAgendada;

    @Column(nullable = false)
    @Builder.Default
    private Boolean lida = false;

    @Column(name = "email_enviado", nullable = false)
    @Builder.Default
    private Boolean emailEnviado = false;

    @Column(name = "criada_em", nullable = false)
    @Builder.Default
    private LocalDateTime criadaEm = LocalDateTime.now();
}