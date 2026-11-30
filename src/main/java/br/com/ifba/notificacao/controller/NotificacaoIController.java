package br.com.ifba.notificacao.controller;


import br.com.ifba.notificacao.dto.NotificacaoContadorDto;
import br.com.ifba.notificacao.dto.NotificacaoGetResponseDto;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.List;

public interface NotificacaoIController {

    @GetMapping("/usuario/{usuarioId}")
    ResponseEntity<List<NotificacaoGetResponseDto>> listarPorUsuario(@PathVariable Long usuarioId);

    @GetMapping("/usuario/{usuarioId}/nao-lidas/count")
    ResponseEntity<NotificacaoContadorDto> contarNaoLidas(@PathVariable Long usuarioId);

    @PatchMapping("/{id}/ler")
    ResponseEntity<Void> marcarComoLida(@PathVariable Long id);

    @PatchMapping("/usuario/{usuarioId}/ler-todas")
    ResponseEntity<Void> marcarTodasComoLidas(@PathVariable Long usuarioId);
}