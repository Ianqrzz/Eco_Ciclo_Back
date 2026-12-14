package br.com.ifba.notificacao.service;

import br.com.ifba.infraestructure.exception.BusinessException;
import br.com.ifba.notificacao.dto.NotificacaoGetResponseDto;
import br.com.ifba.notificacao.entity.Notificacao;
import br.com.ifba.notificacao.repository.NotificacaoIRepository;
import br.com.ifba.solicitacao.entity.SolicitacaoColeta;
import br.com.ifba.solicitacao.entity.StatusSolicitacao;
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
        if (dataRetirada != null) {
            solicitacao.setDataAgendada(dataRetirada);
        }
        notificarAtualizacaoStatus(solicitacao, null);
    }

    @Override
    @Transactional
    public void notificarAtualizacaoStatus(SolicitacaoColeta solicitacao, String detalheExtra) {
        if (solicitacao == null || solicitacao.getMorador() == null) {
            log.warn("Solicitação sem morador/usuário vinculado. Notificação ignorada.");
            return;
        }

        Usuario destinatario = solicitacao.getMorador();
        StatusSolicitacao status = solicitacao.getStatus();
        Long idSolicitacao = solicitacao.getId();

        String titulo;
        String mensagem;
        String assuntoEmail;
        String corCabecalho = "#16a34a"; // Verde padrão
        String corBadgeBg = "#dcfce7";
        String corBadgeTexto = "#166534";
        String blocoDestaqueHtml = "";
        String orientacaoFinal = "Você pode acompanhar todos os detalhes pelo painel do EcoCiclo.";

        switch (status) {
            case ACEITA -> {
                titulo = "Solicitação Aceita! (#" + idSolicitacao + ")";
                assuntoEmail = "EcoCiclo - Sua solicitação #" + idSolicitacao + " foi aceita!";
                mensagem = String.format(
                        "Olá, %s! Sua solicitação de coleta #%d foi ACEITA pela prefeitura e em breve será agendada.",
                        destinatario.getNome(), idSolicitacao
                );
                if (detalheExtra != null && !detalheExtra.isBlank()) {
                    mensagem += " Observação: " + detalheExtra;
                    blocoDestaqueHtml = montarBlocoDestaque("Observação da equipe:", detalheExtra, "#16a34a");
                }
            }
            case AGENDADA -> {
                String dataFormatada = solicitacao.getDataAgendada() != null
                        ? solicitacao.getDataAgendada().format(FORMATTER_DATA_HORA)
                        : "a confirmar pela equipe";
                titulo = "Coleta Agendada! (#" + idSolicitacao + ")";
                assuntoEmail = "EcoCiclo - Sua coleta #" + idSolicitacao + " foi agendada!";
                mensagem = String.format(
                        "Olá, %s! Sua solicitação de coleta #%d teve o status alterado para AGENDADO. A retirada está prevista para %s.",
                        destinatario.getNome(), idSolicitacao, dataFormatada
                );
                blocoDestaqueHtml = montarBlocoDestaque("Data e horário previstos para retirada:", dataFormatada, "#16a34a");
                orientacaoFinal = "Por favor, deixe os resíduos separados e acessíveis no local informado.";
            }
            case EM_ANDAMENTO -> {
                titulo = "Coleta em Andamento (#" + idSolicitacao + ")";
                assuntoEmail = "EcoCiclo - Equipe a caminho para sua coleta #" + idSolicitacao;
                mensagem = String.format(
                        "Olá, %s! A equipe da prefeitura iniciou o atendimento da sua solicitação #%d (EM ANDAMENTO).",
                        destinatario.getNome(), idSolicitacao
                );
                if (detalheExtra != null && !detalheExtra.isBlank()) {
                    mensagem += " Info: " + detalheExtra;
                    blocoDestaqueHtml = montarBlocoDestaque("Informações da equipe:", detalheExtra, "#0284c7");
                }
            }
            case CONCLUIDA -> {
                titulo = "Coleta Concluída! (#" + idSolicitacao + ")";
                assuntoEmail = "EcoCiclo - Sua coleta #" + idSolicitacao + " foi concluída!";
                mensagem = String.format(
                        "Olá, %s! Sua solicitação de coleta #%d foi CONCLUÍDA com sucesso. Obrigado por contribuir com a cidade!",
                        destinatario.getNome(), idSolicitacao
                );
                if (detalheExtra != null && !detalheExtra.isBlank()) {
                    mensagem += " Observação: " + detalheExtra;
                    blocoDestaqueHtml = montarBlocoDestaque("Observação da conclusão:", detalheExtra, "#16a34a");
                }
            }
            case CANCELADA -> {
                String motivo = (detalheExtra != null && !detalheExtra.isBlank())
                        ? detalheExtra
                        : (solicitacao.getMotivoCancelamento() != null ? solicitacao.getMotivoCancelamento() : "Não informado.");
                corCabecalho = "#dc2626"; // Vermelho
                corBadgeBg = "#fee2e2";
                corBadgeTexto = "#991b1b";
                titulo = "Solicitação Cancelada (#" + idSolicitacao + ")";
                assuntoEmail = "EcoCiclo - Sua solicitação #" + idSolicitacao + " foi cancelada";
                mensagem = String.format(
                        "Olá, %s. Sua solicitação de coleta #%d foi CANCELADA pela prefeitura. Motivo: %s",
                        destinatario.getNome(), idSolicitacao, motivo
                );
                blocoDestaqueHtml = montarBlocoDestaque("Motivo do cancelamento informado pela prefeitura:", motivo, "#dc2626");
                orientacaoFinal = "Caso precise, você pode abrir uma nova solicitação a qualquer momento pelo sistema.";
            }
            case REJEITADA -> {
                String motivo = (detalheExtra != null && !detalheExtra.isBlank())
                        ? detalheExtra
                        : (solicitacao.getMotivoRejeicao() != null ? solicitacao.getMotivoRejeicao() : "Não informado.");
                corCabecalho = "#d97706"; // Laranja/Âmbar
                corBadgeBg = "#fef3c7";
                corBadgeTexto = "#92400e";
                titulo = "Solicitação Rejeitada (#" + idSolicitacao + ")";
                assuntoEmail = "EcoCiclo - Atualização sobre sua solicitação #" + idSolicitacao;
                mensagem = String.format(
                        "Olá, %s. Sua solicitação de coleta #%d foi REJEITADA pela prefeitura. Motivo: %s",
                        destinatario.getNome(), idSolicitacao, motivo
                );
                blocoDestaqueHtml = montarBlocoDestaque("Motivo da rejeição:", motivo, "#d97706");
                orientacaoFinal = "Verifique as observações acima e, se necessário, envie uma nova solicitação corrigida.";
            }
            default -> {
                titulo = "Atualização na Solicitação (#" + idSolicitacao + ")";
                assuntoEmail = "EcoCiclo - Atualização na solicitação #" + idSolicitacao;
                mensagem = String.format(
                        "Olá, %s! O status da sua solicitação #%d foi atualizado para %s.",
                        destinatario.getNome(), idSolicitacao, status.name()
                );
            }
        }

        // 1. Salva a notificação no banco (aparece no sino do sistema)
        Notificacao notificacao = Notificacao.builder()
                .destinatario(destinatario)
                .solicitacao(solicitacao)
                .titulo(titulo)
                .mensagem(mensagem)
                .dataRetiradaAgendada(solicitacao.getDataAgendada())
                .lida(false)
                .emailEnviado(false)
                .criadaEm(LocalDateTime.now())
                .build();

        Notificacao salva = notificacaoRepository.save(notificacao);

        // 2. Dispara o e-mail se estiver ativo e o morador tiver e-mail cadastrado
        if (emailAtivo && destinatario.getEmail() != null && !destinatario.getEmail().isBlank()) {
            enviarEmailStatusAsync(
                    salva.getId(),
                    destinatario.getEmail(),
                    destinatario.getNome(),
                    idSolicitacao,
                    status.name(),
                    titulo,
                    assuntoEmail,
                    corCabecalho,
                    corBadgeBg,
                    corBadgeTexto,
                    blocoDestaqueHtml,
                    orientacaoFinal
            );
        }
    }

    private String montarBlocoDestaque(String rotulo, String valor, String corBorda) {
        return """
                <div style="background-color: #f8fafc; border-left: 4px solid %s; padding: 14px; margin: 20px 0;">
                    <p style="margin: 0; font-size: 14px; color: #64748b;">%s</p>
                    <p style="margin: 4px 0 0 0; font-size: 16px; font-weight: bold; color: #0f172a;">%s</p>
                </div>
                """.formatted(corBorda, rotulo, valor);
    }

    @Async
    public void enviarEmailStatusAsync(
            Long notificacaoId,
            String emailDestino,
            String nomeMorador,
            Long solicitacaoId,
            String statusNome,
            String tituloCabecalho,
            String assuntoEmail,
            String corCabecalho,
            String corBadgeBg,
            String corBadgeTexto,
            String blocoDestaqueHtml,
            String orientacaoFinal
    ) {
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");

            helper.setFrom(remetenteEmail);
            helper.setTo(emailDestino);
            helper.setSubject(assuntoEmail);

            String corpoHtml = """
                <div style="font-family: Arial, sans-serif; max-width: 600px; margin: 0 auto; border: 1px solid #e2e8f0; border-radius: 10px; overflow: hidden;">
                    <div style="background-color: %s; color: #ffffff; padding: 20px; text-align: center;">
                        <h2 style="margin: 0;">%s</h2>
                    </div>
                    <div style="padding: 24px; color: #1e293b;">
                        <p>Olá, <strong>%s</strong>!</p>
                        <p>Sua solicitação de coleta verde <strong>#%d</strong> teve o status atualizado para <span style="background-color: %s; color: %s; padding: 3px 8px; border-radius: 4px; font-weight: bold;">%s</span>.</p>
                        %s
                        <p style="font-size: 14px; color: #475569;">%s</p>
                    </div>
                    <div style="background-color: #f1f5f9; padding: 12px; text-align: center; font-size: 12px; color: #64748b;">
                        EcoCiclo • Gestão Inteligente de Coleta Verde
                    </div>
                </div>
                """.formatted(
                    corCabecalho,
                    tituloCabecalho,
                    nomeMorador,
                    solicitacaoId,
                    corBadgeBg,
                    corBadgeTexto,
                    statusNome,
                    blocoDestaqueHtml,
                    orientacaoFinal
            );

            helper.setText(corpoHtml, true);
            mailSender.send(mimeMessage);

            notificacaoRepository.findById(notificacaoId).ifPresent(n -> {
                n.setEmailEnviado(true);
                notificacaoRepository.save(n);
            });

            log.info("E-mail de status ({}) enviado com sucesso para {} (Solicitação #{})", statusNome, emailDestino, solicitacaoId);
        } catch (Exception ex) {
            log.error("Falha ao enviar e-mail de status ({}) para {}: {}", statusNome, emailDestino, ex.getMessage());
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

    @Override
    @Transactional
    public void notificarPrefeitura(SolicitacaoColeta solicitacao, String titulo, String mensagem, List<Usuario> usuariosPrefeitura) {
        if (usuariosPrefeitura == null || usuariosPrefeitura.isEmpty()) return;

        for (Usuario admin : usuariosPrefeitura) {
            Notificacao notificacao = Notificacao.builder()
                    .destinatario(admin)
                    .solicitacao(solicitacao)
                    .titulo(titulo)
                    .mensagem(mensagem)
                    .lida(false)
                    .emailEnviado(false)
                    .criadaEm(LocalDateTime.now())
                    .build();

            notificacaoRepository.save(notificacao);
        }
    }
}

