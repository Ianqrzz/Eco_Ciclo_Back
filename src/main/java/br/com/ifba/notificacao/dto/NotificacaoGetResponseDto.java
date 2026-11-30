package br.com.ifba.notificacao.dto;

import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificacaoGetResponseDto {
    private Long id;
    private Long solicitacaoId;
    private String titulo;
    private String mensagem;
    private LocalDateTime dataRetiradaAgendada;
    private Boolean lida;
    private Boolean emailEnviado;
    private LocalDateTime criadaEm;
}