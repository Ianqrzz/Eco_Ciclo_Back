package br.com.ifba.solicitacao.repository;

import br.com.ifba.solicitacao.dto.request.TipoDataFiltro;

import java.time.LocalDate;
import java.util.List;

public interface SolicitacaoColetaCustomRepository {

    List<Object[]> countSolicitacoesByStatusNoPeriodo(LocalDate dataInicio, LocalDate dataFim, TipoDataFiltro tipoData);

    List<Object[]> countSolicitacoesByTipoResiduoNoPeriodo(LocalDate dataInicio, LocalDate dataFim, TipoDataFiltro tipoData);

    List<Object[]> countSolicitacoesByBairroNoPeriodo(LocalDate dataInicio, LocalDate dataFim, TipoDataFiltro tipoData);
}
