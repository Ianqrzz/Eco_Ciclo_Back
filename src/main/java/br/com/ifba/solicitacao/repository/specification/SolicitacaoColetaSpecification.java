package br.com.ifba.solicitacao.repository.specification;

import br.com.ifba.endereco.entity.Endereco;
import br.com.ifba.morador.entity.Morador;
import br.com.ifba.solicitacao.dto.request.SolicitacaoColetaFiltroDto;
import br.com.ifba.solicitacao.dto.request.TipoDataFiltro;
import br.com.ifba.solicitacao.entity.ItemColeta;
import br.com.ifba.solicitacao.entity.SolicitacaoColeta;
import jakarta.persistence.criteria.*;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

public class SolicitacaoColetaSpecification {

    public static Specification<SolicitacaoColeta> comFiltro(SolicitacaoColetaFiltroDto filtro) {
        return (root, query, criteriaBuilder) -> {
            if (filtro == null) {
                return criteriaBuilder.conjunction();
            }

            List<Predicate> predicates = new ArrayList<>();

            // 1. Filtro por Status
            if (filtro.getStatus() != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), filtro.getStatus()));
            }

            // 2. Filtro por Tipo de Resíduo via EXISTS (evita multiplicação de linhas e DISTINCT)
            if (filtro.getTipoResiduo() != null) {
                Subquery<Long> subquery = query.subquery(Long.class);
                Root<ItemColeta> itemRoot = subquery.from(ItemColeta.class);
                subquery.select(criteriaBuilder.literal(1L))
                        .where(
                                criteriaBuilder.equal(itemRoot.get("solicitacaoColeta"), root),
                                criteriaBuilder.equal(itemRoot.get("tipoResiduo"), filtro.getTipoResiduo())
                        );
                predicates.add(criteriaBuilder.exists(subquery));
            }

            boolean temBairro = filtro.getBairro() != null && !filtro.getBairro().isBlank();
            boolean temTermo = filtro.getTermo() != null && !filtro.getTermo().isBlank();

            // Reutiliza um único join de Endereco quando bairro e termo são usados juntos
            Join<SolicitacaoColeta, Endereco> joinEndereco = null;
            if (temBairro || temTermo) {
                joinEndereco = root.join("enderecoColeta", temBairro ? JoinType.INNER : JoinType.LEFT);
            }

            // 3. Filtro por Bairro
            if (temBairro) {
                predicates.add(criteriaBuilder.like(
                        criteriaBuilder.lower(joinEndereco.get("bairro")),
                        "%" + filtro.getBairro().trim().toLowerCase() + "%"
                ));
            }

            // 4. Filtro por Intervalo de Datas conforme o tipo de data selecionado
            predicates.addAll(criarPredicadosPeriodo(
                    criteriaBuilder,
                    root,
                    filtro.getDataInicio(),
                    filtro.getDataFim(),
                    filtro.getTipoData()
            ));

            // 5. Busca Geral por Termo (Protocolo, Equipe, Morador, Telefone, Logradouro, Bairro)
            if (temTermo) {
                String pattern = "%" + filtro.getTermo().trim().toLowerCase() + "%";
                Join<SolicitacaoColeta, Morador> joinMorador = root.join("morador", JoinType.LEFT);

                Predicate protocoloMatch = criteriaBuilder.like(criteriaBuilder.lower(root.get("protocolo")), pattern);
                Predicate equipeMatch = criteriaBuilder.like(criteriaBuilder.lower(root.get("responsavelEquipe")), pattern);
                Predicate moradorNomeMatch = criteriaBuilder.like(criteriaBuilder.lower(joinMorador.get("nome")), pattern);
                Predicate moradorEmailMatch = criteriaBuilder.like(criteriaBuilder.lower(joinMorador.get("email")), pattern);
                Predicate moradorTelefoneMatch = criteriaBuilder.like(criteriaBuilder.lower(joinMorador.get("telefone")), pattern);
                Predicate logradouroMatch = criteriaBuilder.like(criteriaBuilder.lower(joinEndereco.get("logradouro")), pattern);
                Predicate bairroMatch = criteriaBuilder.like(criteriaBuilder.lower(joinEndereco.get("bairro")), pattern);

                predicates.add(criteriaBuilder.or(
                        protocoloMatch,
                        equipeMatch,
                        moradorNomeMatch,
                        moradorEmailMatch,
                        moradorTelefoneMatch,
                        logradouroMatch,
                        bairroMatch
                ));
            }

            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

    /**
     * Cria predicados de intervalo semiaberto [dataInicio 00:00, dataFim + 1 dia 00:00)
     * para evitar arredondamento de nanossegundos do LocalTime.MAX no PostgreSQL.
     */
    public static List<Predicate> criarPredicadosPeriodo(
            CriteriaBuilder criteriaBuilder,
            Root<SolicitacaoColeta> root,
            LocalDate dataInicio,
            LocalDate dataFim,
            TipoDataFiltro tipoData) {

        List<Predicate> predicates = new ArrayList<>();
        String campoData = TipoDataFiltro.ouPadrao(tipoData).getCampoEntidade();
        Path<LocalDateTime> caminhoData = root.get(campoData);

        if (dataInicio != null) {
            predicates.add(criteriaBuilder.greaterThanOrEqualTo(
                    caminhoData,
                    dataInicio.atStartOfDay()
            ));
        }
        if (dataFim != null) {
            predicates.add(criteriaBuilder.lessThan(
                    caminhoData,
                    dataFim.plusDays(1).atStartOfDay()
            ));
        }

        return predicates;
    }
}
