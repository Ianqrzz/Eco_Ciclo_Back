package br.com.ifba.notificacao.service;

import br.com.ifba.infraestructure.exception.BusinessException;
import br.com.ifba.notificacao.dto.NotificacaoGetResponseDto;
import br.com.ifba.notificacao.entity.Notificacao;
import br.com.ifba.notificacao.repository.NotificacaoIRepository;
import br.com.ifba.solicitacao.entity.SolicitacaoColeta;
import br.com.ifba.usuario.entity.Usuario;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificacaoService implements NotificacaoIService {

    private final NotificacaoIRepository notificacaoRepository;
    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:no-reply@ecociclo.com.br}")
    private String remetenteEmail;

    @Value("${ecociclo.notificacao.email.ativo:true}")
    private boolean emailAtivo;

    private static final DateTimeFormatter FORMATTER_DATA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");

    @Override
    @Transactional
    public void notificarAgendamentoColeta(SolicitacaoColeta solicitacao, LocalDateTime dataRetirada) {
        if (solicitacao == null || solicitacao.getMorador() == null) {
            log.warn("Solicitação sem morador/usuário vinculado. Notificação ignorada.");
            return;
        }

        Usuario destinatario = solicitacao.getMorador();
        String dataFormatada = dataRetirada != null
                ? dataRetirada.format(FORMATTER_DATA_HORA)
                : "a confirmar pela equipe";

        String titulo = "Coleta Agendada! (#" + solicitacao.getId() + ")";
        String mensagem = String.format(
                "Olá, %s! Sua solicitação de coleta #%d teve o status alterado para AGENDADO. " +
                        "A retirada está prevista para %s.",
                destinatario.getNome(),
                solicitacao.getId(),
                dataFormatada
        );

        // 1. Persiste a notificação Push / In-App no banco para o morador visualizar em tempo real
        Notificacao notificacao = Notificacao.builder()
                .destinatario(destinatario)
                .solicitacao(solicitacao)
                .titulo(titulo)
                .mensagem(mensagem)
                .dataRetiradaAgendada(dataRetirada)
                .lida(false)
                .emailEnviado(false)
                .criadaEm(LocalDateTime.now())
                .build();

        Notificacao salva = notificacaoRepository.save(notificacao);

        // 2. Dispara o e-mail automático de forma assíncrona
        if (emailAtivo && destinatario.getEmail() != null && !destinatario.getEmail().isBlank()) {
            enviarEmailAgendamentoAsync(salva.getId(), destinatario.getEmail(), destinatario.getNome(), solicitacao.getId(), dataFormatada);
        }
    }

    @Async
    protected void enviarEmailAgendamentoAsync(
            Long notificacaoId,
            String emailDestino,
            String nomeMorador,
            Long solicitacaoId,
            String dataFormatada
    ) {
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(remetenteEmail);
            helper.setTo(emailDestino);
            helper.setSubject("EcoCiclo - Sua coleta #" + solicitacaoId + " foi agendada!");

            String corpoHtml = """
                <div style="font-family: Arial, sans-serif; max-width: 600px; margin: 0 auto; border: 1px solid #e2e8f0; border-radius: 10px; overflow: hidden;">
                    <div style="background-color: #16a34a; color: #ffffff; padding: 20px; text-align: center;">
                        <h2 style="margin: 0;">EcoCiclo - Coleta Agendada</h2>
                    </div>
                    <div style="padding: 24px; color: #1e293b;">
                        <p>Olá, <strong>%s</strong>!</p>
                        <p>Temos uma ótima notícia: sua solicitação de coleta verde <strong>#%d</strong> foi atualizada para o status <span style="background-color: #dcfce7; color: #166534; padding: 3px 8px; border-radius: 4px; font-weight: bold;">AGENDADO</span>.</p>
                        <div style="background-color: #f8fafc; border-left: 4px solid #16a34a; padding: 14px; margin: 20px 0;">
                            <p style="margin: 0; font-size: 14px; color: #64748b;">Data e horário previstos para retirada:</p>
                            <p style="margin: 4px 0 0 0; font-size: 18px; font-weight: bold; color: #0f172a;">%s</p>
                        </div>
                        <p style="font-size: 14px; color: #475569;">Por favor, deixe os resíduos separados e acessíveis no local informado.</p>
                    </div>
                    <div style="background-color: #f1f5f9; padding: 12px; text-align: center; font-size: 12px; color: #64748b;">
                        EcoCiclo • Gestão Inteligente de Coleta Verde
                    </div>
                </div>
                """.formatted(nomeMorador, solicitacaoId, dataFormatada);

            helper.setText(corpoHtml, true);
            mailSender.send(mimeMessage);

            notificacaoRepository.findById(notificacaoId).ifPresent(n -> {
                n.setEmailEnviado(true);
                notificacaoRepository.save(n);
            });

            log.info("E-mail de agendamento enviado com sucesso para {} (Solicitação #{})", emailDestino, solicitacaoId);
        } catch (Exception ex) {
            log.error("Falha ao enviar e-mail de agendamento para {}: {}", emailDestino, ex.getMessage());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<NotificacaoGetResponseDto> listarPorUsuario(Long usuarioId) {
        return notificacaoRepository.findByDestinatarioIdOrderByCriadaEmDesc(usuarioId)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public long contarNaoLidas(Long usuarioId) {
        return notificacaoRepository.countByDestinatarioIdAndLidaFalse(usuarioId);
    }

    @Override
    @Transactional
    public void marcarComoLida(Long notificacaoId) {
        Notificacao notificacao = notificacaoRepository.findById(notificacaoId)
                .orElseThrow(() -> new BusinessException("Notificação não encontrada."));
        notificacao.setLida(true);
        notificacaoRepository.save(notificacao);
    }

    @Override
    @Transactional
    public void marcarTodasComoLidas(Long usuarioId) {
        List<Notificacao> lista = notificacaoRepository.findByDestinatarioIdOrderByCriadaEmDesc(usuarioId);
        lista.forEach(n -> n.setLida(true));
        notificacaoRepository.saveAll(lista);
    }

    private NotificacaoGetResponseDto toDto(Notificacao n) {
        return NotificacaoGetResponseDto.builder()
                .id(n.getId())
                .solicitacaoId(n.getSolicitacao() != null ? n.getSolicitacao().getId() : null)
                .titulo(n.getTitulo())
                .mensagem(n.getMensagem())
                .dataRetiradaAgendada(n.getDataRetiradaAgendada())
                .lida(n.getLida())
                .emailEnviado(n.getEmailEnviado())
                .criadaEm(n.getCriadaEm())
                .build();
    }
}