package br.com.ifba.solicitacao.service;

import br.com.ifba.infraestructure.exception.BusinessException;
import br.com.ifba.notificacao.service.NotificacaoIService;
import br.com.ifba.solicitacao.dto.request.SolicitacaoColetaFiltroDto;
import br.com.ifba.solicitacao.dto.request.TipoDataFiltro;
import br.com.ifba.solicitacao.dto.response.PainelBacklogEstatisticasDto;
import br.com.ifba.solicitacao.entity.SolicitacaoColeta;
import br.com.ifba.solicitacao.entity.StatusSolicitacao;
import br.com.ifba.solicitacao.entity.TipoResiduo;
import br.com.ifba.solicitacao.repository.SolicitacaoColetaIRepository;
import br.com.ifba.solicitacao.repository.specification.SolicitacaoColetaSpecification;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PainelAdministrativoService implements PainelAdministrativoIService {

    private static final Logger logger = LoggerFactory.getLogger(PainelAdministrativoService.class);

    private final SolicitacaoColetaIRepository solicitacaoColetaRepository;
    private final NotificacaoIService notificacaoService;

    @Override
    @Transactional(readOnly = true)
    public Page<SolicitacaoColeta> listarBacklog(SolicitacaoColetaFiltroDto filtro, Pageable pageable) {
        if (filtro != null) {
            validarIntervaloDatas(filtro.getDataInicio(), filtro.getDataFim());
        }
        logger.info("Listando solicitações no backlog administrativo da prefeitura com filtros: {}", filtro);
        return solicitacaoColetaRepository.findAll(SolicitacaoColetaSpecification.comFiltro(filtro), pageable);
    }

    @Override
    @Transactional(readOnly = true)
    public SolicitacaoColeta obterDetalhes(Long id) {
        if (id == null) {
            throw new BusinessException("O identificador da solicitação é obrigatório.");
        }
        return solicitacaoColetaRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Solicitação não encontrada no painel administrativo para o ID: " + id));
    }

    @Override
    @Transactional
    public SolicitacaoColeta aceitarSolicitacao(Long id, String observacoesEquipe) {
        logger.info("Equipe municipal aceitando solicitação ID {}", id);
        SolicitacaoColeta solicitacao = obterDetalhes(id);

        if (solicitacao.getStatus().isTerminal()) {
            throw new BusinessException(String.format(
                    "Não é possível aceitar uma solicitação que já foi finalizada como %s.",
                    solicitacao.getStatus().getDescricao()
            ));
        }

        solicitacao.setStatus(StatusSolicitacao.ACEITA);
        if (observacoesEquipe != null && !observacoesEquipe.trim().isBlank()) {
            solicitacao.setObservacoesEquipe(observacoesEquipe.trim());
        }

        SolicitacaoColeta salva = solicitacaoColetaRepository.save(solicitacao);
        notificacaoService.notificarAtualizacaoStatus(salva, salva.getObservacoesEquipe());

        logger.info("Solicitação protocolo {} aceita com sucesso pela equipe municipal", salva.getProtocolo());
        return salva;
    }

    @Override
    @Transactional
    public SolicitacaoColeta rejeitarSolicitacao(Long id, String motivoRejeicao) {
        logger.info("Equipe municipal rejeitando solicitação ID {}", id);

        if (motivoRejeicao == null || motivoRejeicao.trim().isBlank()) {
            throw new BusinessException("Para rejeitar a solicitação, é obrigatório informar o motivo da rejeição.");
        }

        SolicitacaoColeta solicitacao = obterDetalhes(id);

        if (solicitacao.getStatus().isTerminal()) {
            throw new BusinessException(String.format(
                    "Não é possível rejeitar uma solicitação que já foi finalizada como %s.",
                    solicitacao.getStatus().getDescricao()
            ));
        }

        solicitacao.setStatus(StatusSolicitacao.REJEITADA);
        solicitacao.setMotivoRejeicao(motivoRejeicao.trim());

        SolicitacaoColeta salva = solicitacaoColetaRepository.save(solicitacao);
        notificacaoService.notificarAtualizacaoStatus(salva, salva.getMotivoRejeicao());

        logger.info("Solicitação protocolo {} rejeitada pela equipe municipal. Motivo: {}", salva.getProtocolo(), motivoRejeicao);
        return salva;
    }

    @Override
    @Transactional
    public SolicitacaoColeta atualizarStatus(Long id, StatusSolicitacao novoStatus, String observacoesEquipe, String motivoCancelamento) {
        logger.info("Atualizando status da solicitação ID {} para {}", id, novoStatus);

        if (novoStatus == null) {
            throw new BusinessException("O novo status da solicitação é obrigatório.");
        }

        SolicitacaoColeta solicitacao = obterDetalhes(id);

        if (solicitacao.getStatus().isTerminal()) {
            throw new BusinessException(String.format(
                    "Não é permitido alterar o status de uma solicitação que já foi finalizada como %s.",
                    solicitacao.getStatus().getDescricao()
            ));
        }

        if (novoStatus == StatusSolicitacao.CANCELADA) {
            if (motivoCancelamento == null || motivoCancelamento.trim().isBlank()) {
                throw new BusinessException("Para cancelar a solicitação, é obrigatório informar o motivo do cancelamento.");
            }
            solicitacao.setMotivoCancelamento(motivoCancelamento.trim());
        }

        if (novoStatus == StatusSolicitacao.AGENDADA && solicitacao.getDataAgendada() == null) {
            throw new BusinessException("Para definir o status como AGENDADA, utilize a funcionalidade de agendamento com data futura e equipe responsável.");
        }

        if (novoStatus == StatusSolicitacao.CONCLUIDA) {
            solicitacao.setDataConclusao(LocalDateTime.now());
        }

        if (observacoesEquipe != null && !observacoesEquipe.trim().isBlank()) {
            solicitacao.setObservacoesEquipe(observacoesEquipe.trim());
        }

        solicitacao.setStatus(novoStatus);
        SolicitacaoColeta salva = solicitacaoColetaRepository.save(solicitacao);

        String detalheNotificacao = (novoStatus == StatusSolicitacao.CANCELADA)
                ? salva.getMotivoCancelamento()
                : salva.getObservacoesEquipe();

        notificacaoService.notificarAtualizacaoStatus(salva, detalheNotificacao);

        logger.info("Status da solicitação protocolo {} atualizado com sucesso para {}", salva.getProtocolo(), novoStatus);
        return salva;
    }

    @Override
    @Transactional
    public SolicitacaoColeta agendarColeta(Long id, LocalDateTime dataAgendada, String responsavelEquipe, String observacoesEquipe) {
        logger.info("Agendando coleta para a solicitação ID {} para a data {}", id, dataAgendada);

        SolicitacaoColeta solicitacao = obterDetalhes(id);

        if (solicitacao.getStatus().isTerminal()) {
            throw new BusinessException(String.format(
                    "Não é possível agendar uma solicitação com status finalizado (%s).",
                    solicitacao.getStatus().getDescricao()
            ));
        }

        if (dataAgendada == null || dataAgendada.isBefore(LocalDateTime.now())) {
            throw new BusinessException("A data agendada deve ser uma data e hora futura.");
        }

        if (responsavelEquipe == null || responsavelEquipe.trim().isBlank()) {
            throw new BusinessException("A identificação da equipe ou veículo responsável é obrigatória.");
        }

        solicitacao.setDataAgendada(dataAgendada);
        solicitacao.setResponsavelEquipe(responsavelEquipe.trim());
        solicitacao.setStatus(StatusSolicitacao.AGENDADA);

        if (observacoesEquipe != null && !observacoesEquipe.trim().isBlank()) {
            solicitacao.setObservacoesEquipe(observacoesEquipe.trim());
        }

        SolicitacaoColeta salva = solicitacaoColetaRepository.save(solicitacao);
        notificacaoService.notificarAgendamentoColeta(salva, salva.getDataAgendada());

        logger.info("Coleta protocolo {} agendada com sucesso para {}", salva.getProtocolo(), dataAgendada);
        return salva;
    }

    @Override
    @Transactional
    public List<SolicitacaoColeta> agendarEmLote(List<Long> solicitacoesIds, LocalDateTime dataAgendada, String responsavelEquipe, String observacoesEquipe) {
        if (solicitacoesIds == null || solicitacoesIds.isEmpty()) {
            throw new BusinessException("A lista de solicitações para agendamento em lote não pode estar vazia.");
        }

        logger.info("Agendando lote de {} solicitações para {}", solicitacoesIds.size(), dataAgendada);
        List<SolicitacaoColeta> atualizadas = new ArrayList<>();

        for (Long id : solicitacoesIds) {
            atualizadas.add(agendarColeta(id, dataAgendada, responsavelEquipe, observacoesEquipe));
        }

        return atualizadas;
    }

    @Override
    @Transactional(readOnly = true)
    public PainelBacklogEstatisticasDto obterEstatisticasBacklog() {
        return obterEstatisticasBacklog(null, null, null);
    }

    @Override
    @Transactional(readOnly = true)
    public PainelBacklogEstatisticasDto obterEstatisticasBacklog(LocalDate dataInicio, LocalDate dataFim, TipoDataFiltro tipoData) {
        validarIntervaloDatas(dataInicio, dataFim);
        boolean filtrarPorData = dataInicio != null || dataFim != null;
        logger.info("Calculando estatísticas do backlog da coleta verde (dataInicio={}, dataFim={}, tipoData={})",
                dataInicio, dataFim, tipoData);

        List<Object[]> resultadosStatus = filtrarPorData
                ? solicitacaoColetaRepository.countSolicitacoesByStatusNoPeriodo(dataInicio, dataFim, tipoData)
                : solicitacaoColetaRepository.countSolicitacoesByStatus();

        Map<StatusSolicitacao, Long> porStatus = new EnumMap<>(StatusSolicitacao.class);
        long total = 0L;
        for (Object[] linha : resultadosStatus) {
            StatusSolicitacao status = (StatusSolicitacao) linha[0];
            long count = ((Number) linha[1]).longValue();
            porStatus.put(status, count);
            total += count;
        }

        Map<TipoResiduo, Long> porTipoResiduo = new EnumMap<>(TipoResiduo.class);
        for (TipoResiduo tipo : TipoResiduo.values()) {
            porTipoResiduo.put(tipo, 0L);
        }
        List<Object[]> resultadosResiduo = filtrarPorData
                ? solicitacaoColetaRepository.countSolicitacoesByTipoResiduoNoPeriodo(dataInicio, dataFim, tipoData)
                : solicitacaoColetaRepository.countSolicitacoesByTipoResiduo();
        for (Object[] linha : resultadosResiduo) {
            TipoResiduo tipo = (TipoResiduo) linha[0];
            Long count = ((Number) linha[1]).longValue();
            porTipoResiduo.put(tipo, count);
        }

        Map<String, Long> porBairro = new LinkedHashMap<>();
        List<Object[]> resultadosBairro = filtrarPorData
                ? solicitacaoColetaRepository.countSolicitacoesByBairroNoPeriodo(dataInicio, dataFim, tipoData)
                : solicitacaoColetaRepository.countSolicitacoesByBairro();
        for (Object[] linha : resultadosBairro) {
            String bairro = (String) linha[0];
            Long count = ((Number) linha[1]).longValue();
            porBairro.put(bairro, count);
        }

        return PainelBacklogEstatisticasDto.builder()
                .totalSolicitacoes(total)
                .totalPendentes(porStatus.getOrDefault(StatusSolicitacao.PENDENTE, 0L))
                .totalEmAnalise(porStatus.getOrDefault(StatusSolicitacao.EM_ANALISE, 0L))
                .totalAceitas(porStatus.getOrDefault(StatusSolicitacao.ACEITA, 0L))
                .totalAgendadas(porStatus.getOrDefault(StatusSolicitacao.AGENDADA, 0L))
                .totalEmAndamento(porStatus.getOrDefault(StatusSolicitacao.EM_ANDAMENTO, 0L))
                .totalConcluidas(porStatus.getOrDefault(StatusSolicitacao.CONCLUIDA, 0L))
                .totalCanceladas(porStatus.getOrDefault(StatusSolicitacao.CANCELADA, 0L))
                .totalRejeitadas(porStatus.getOrDefault(StatusSolicitacao.REJEITADA, 0L))
                .porTipoResiduo(porTipoResiduo)
                .porBairro(porBairro)
                .build();
    }

    private void validarIntervaloDatas(LocalDate dataInicio, LocalDate dataFim) {
        if (dataInicio != null && dataFim != null && dataInicio.isAfter(dataFim)) {
            throw new BusinessException("A data inicial não pode ser posterior à data final.");
        }
    }
}
