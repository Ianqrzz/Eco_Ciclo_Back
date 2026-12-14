package br.com.ifba.notificacao.service;


import br.com.ifba.notificacao.dto.NotificacaoGetResponseDto;
import br.com.ifba.solicitacao.entity.SolicitacaoColeta;
import br.com.ifba.usuario.entity.Usuario;

import java.time.LocalDateTime;
import java.util.List;

public interface NotificacaoIService {
    void notificarAgendamentoColeta(SolicitacaoColeta solicitacao, LocalDateTime dataRetirada);
    void notificarAtualizacaoStatus(SolicitacaoColeta solicitacao, String detalheExtra);
    void notificarPrefeitura(SolicitacaoColeta solicitacao, String titulo, String mensagem, List<Usuario> usuariosPrefeitura);
    List<NotificacaoGetResponseDto> listarPorUsuario(Long usuarioId);
    long contarNaoLidas(Long usuarioId);
    void marcarComoLida(Long notificacaoId);
    void marcarTodasComoLidas(Long usuarioId);
}