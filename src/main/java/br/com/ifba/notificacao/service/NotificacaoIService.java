package br.com.ifba.notificacao.service;


import br.com.ifba.notificacao.dto.NotificacaoGetResponseDto;
import br.com.ifba.solicitacao.entity.SolicitacaoColeta;

import java.time.LocalDateTime;
import java.util.List;

public interface NotificacaoIService {
    void notificarAgendamentoColeta(SolicitacaoColeta solicitacao, LocalDateTime dataRetirada);
    List<NotificacaoGetResponseDto> listarPorUsuario(Long usuarioId);
    long contarNaoLidas(Long usuarioId);
    void marcarComoLida(Long notificacaoId);
    void marcarTodasComoLidas(Long usuarioId);
}