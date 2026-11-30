package br.com.ifba.notificacao.controller;


import br.com.ifba.notificacao.dto.NotificacaoContadorDto;
import br.com.ifba.notificacao.dto.NotificacaoGetResponseDto;
import br.com.ifba.notificacao.service.NotificacaoIService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/notificacoes")
@CrossOrigin(origins = "*")
@RequiredArgsConstructor
public class NotificacaoController implements NotificacaoIController {

    private final NotificacaoIService notificacaoService;

    @Override
    public ResponseEntity<List<NotificacaoGetResponseDto>> listarPorUsuario(Long usuarioId) {
        return ResponseEntity.ok(notificacaoService.listarPorUsuario(usuarioId));
    }

    @Override
    public ResponseEntity<NotificacaoContadorDto> contarNaoLidas(Long usuarioId) {
        long total = notificacaoService.contarNaoLidas(usuarioId);
        return ResponseEntity.ok(new NotificacaoContadorDto(total));
    }

    @Override
    public ResponseEntity<Void> marcarComoLida(Long id) {
        notificacaoService.marcarComoLida(id);
        return ResponseEntity.noContent().build();
    }

    @Override
    public ResponseEntity<Void> marcarTodasComoLidas(Long usuarioId) {
        notificacaoService.marcarTodasComoLidas(usuarioId);
        return ResponseEntity.noContent().build();
    }
}