package br.com.ifba.solicitacao.repository;

import br.com.ifba.endereco.entity.Endereco;
import br.com.ifba.solicitacao.dto.request.TipoDataFiltro;
import br.com.ifba.solicitacao.entity.ItemColeta;
import br.com.ifba.solicitacao.entity.SolicitacaoColeta;
import br.com.ifba.solicitacao.repository.specification.SolicitacaoColetaSpecification;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class SolicitacaoColetaCustomRepositoryImpl implements SolicitacaoColetaCustomRepository {

    private final EntityManager entityManager;

    @Override
    public List<Object[]> countSolicitacoesByStatusNoPeriodo(LocalDate dataInicio, LocalDate dataFim, TipoDataFiltro tipoData) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Object[]> cq = cb.createQuery(Object[].class);
        Root<SolicitacaoColeta> root = cq.from(SolicitacaoColeta.class);

        List<Predicate> predicates = SolicitacaoColetaSpecification.criarPredicadosPeriodo(cb, root, dataInicio, dataFim, tipoData);
        cq.multiselect(root.get("status"), cb.count(root));
        if (!predicates.isEmpty()) {
            cq.where(predicates.toArray(new Predicate[0]));
        }
        cq.groupBy(root.get("status"));
        return entityManager.createQuery(cq).getResultList();
    }

    @Override
    public List<Object[]> countSolicitacoesByTipoResiduoNoPeriodo(LocalDate dataInicio, LocalDate dataFim, TipoDataFiltro tipoData) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Object[]> cq = cb.createQuery(Object[].class);
        Root<SolicitacaoColeta> root = cq.from(SolicitacaoColeta.class);
        Join<SolicitacaoColeta, ItemColeta> joinItens = root.join("itens", JoinType.INNER);

        List<Predicate> predicates = SolicitacaoColetaSpecification.criarPredicadosPeriodo(cb, root, dataInicio, dataFim, tipoData);
        cq.multiselect(joinItens.get("tipoResiduo"), cb.countDistinct(root));
        if (!predicates.isEmpty()) {
            cq.where(predicates.toArray(new Predicate[0]));
        }
        cq.groupBy(joinItens.get("tipoResiduo"));
        return entityManager.createQuery(cq).getResultList();
    }

    @Override
    public List<Object[]> countSolicitacoesByBairroNoPeriodo(LocalDate dataInicio, LocalDate dataFim, TipoDataFiltro tipoData) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Object[]> cq = cb.createQuery(Object[].class);
        Root<SolicitacaoColeta> root = cq.from(SolicitacaoColeta.class);
        Join<SolicitacaoColeta, Endereco> joinEndereco = root.join("enderecoColeta", JoinType.INNER);

        List<Predicate> predicates = SolicitacaoColetaSpecification.criarPredicadosPeriodo(cb, root, dataInicio, dataFim, tipoData);
        predicates.add(cb.isNotNull(joinEndereco.get("bairro")));
        predicates.add(cb.notEqual(cb.trim(joinEndereco.get("bairro")), ""));

        Expression<Long> contagem = cb.count(root);
        cq.multiselect(joinEndereco.get("bairro"), contagem);
        cq.where(predicates.toArray(new Predicate[0]));
        cq.groupBy(joinEndereco.get("bairro"));
        cq.orderBy(cb.desc(contagem));
        return entityManager.createQuery(cq).getResultList();
    }
}
