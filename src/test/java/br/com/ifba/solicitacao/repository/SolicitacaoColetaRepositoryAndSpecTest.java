package br.com.ifba.solicitacao.repository;

import br.com.ifba.eco_ciclo_back.EcoCicloBackApplication;
import br.com.ifba.endereco.entity.Endereco;
import br.com.ifba.morador.entity.Morador;
import br.com.ifba.morador.repository.MoradorIRepository;
import br.com.ifba.solicitacao.dto.request.SolicitacaoColetaFiltroDto;
import br.com.ifba.solicitacao.dto.request.TipoDataFiltro;
import br.com.ifba.solicitacao.entity.ItemColeta;
import br.com.ifba.solicitacao.entity.SolicitacaoColeta;
import br.com.ifba.solicitacao.entity.StatusSolicitacao;
import br.com.ifba.solicitacao.entity.TipoResiduo;
import br.com.ifba.solicitacao.repository.specification.SolicitacaoColetaSpecification;
import br.com.ifba.usuario.entity.Perfil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest
@ContextConfiguration(classes = EcoCicloBackApplication.class)
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:solicitacaotest;DB_CLOSE_DELAY=-1",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
class SolicitacaoColetaRepositoryAndSpecTest {

    @Autowired
    private SolicitacaoColetaIRepository solicitacaoRepository;

    @Autowired
    private MoradorIRepository moradorRepository;

    private Morador morador;

    @BeforeEach
    void setUp() {
        solicitacaoRepository.deleteAll();
        moradorRepository.deleteAll();

        morador = new Morador();
        morador.setNome("Carlos Pereira");
        morador.setEmail("carlos@irece.test");
        morador.setSenhaHash("hash");
        morador.setPerfil(Perfil.MORADOR);
        morador.setTelefone("74999991111");
        morador = moradorRepository.save(morador);

        // Solicitação 1: solicitada em 10/11, agendada para 20/11, no Centro, com 2 itens do mesmo tipo
        SolicitacaoColeta s1 = criarSolicitacao(
                "CV-20261110-AAA111",
                StatusSolicitacao.AGENDADA,
                "Centro",
                "Rua Caraíbas",
                LocalDateTime.of(2026, 11, 10, 9, 0),
                LocalDateTime.of(2026, 11, 20, 14, 0),
                null,
                "Equipe Norte",
                TipoResiduo.MOVEIS
        );
        s1.adicionarItem(ItemColeta.builder()
                .tipoResiduo(TipoResiduo.MOVEIS)
                .descricao("Cadeira")
                .quantidade(2)
                .build());

        // Solicitação 2: solicitada em 15/11 às 23:59:59, concluída em 18/11, em São José
        SolicitacaoColeta s2 = criarSolicitacao(
                "CV-20261115-BBB222",
                StatusSolicitacao.CONCLUIDA,
                "São José",
                "Avenida Tertuliano Cambuí",
                LocalDateTime.of(2026, 11, 15, 23, 59, 59),
                LocalDateTime.of(2026, 11, 17, 10, 0),
                LocalDateTime.of(2026, 11, 18, 16, 30),
                "Caminhão 02",
                TipoResiduo.PNEUS
        );

        // Solicitação 3: solicitada em 16/11 00:00:00 (não deve cair em dataFim = 15/11!)
        SolicitacaoColeta s3 = criarSolicitacao(
                "CV-20261116-CCC333",
                StatusSolicitacao.PENDENTE,
                "Centro",
                "Rua das Flores",
                LocalDateTime.of(2026, 11, 16, 0, 0, 0),
                null,
                null,
                null,
                TipoResiduo.ELETRONICOS
        );

        solicitacaoRepository.saveAll(List.of(s1, s2, s3));
    }

    private SolicitacaoColeta criarSolicitacao(
            String protocolo,
            StatusSolicitacao status,
            String bairro,
            String logradouro,
            LocalDateTime dataSolicitacao,
            LocalDateTime dataAgendada,
            LocalDateTime dataConclusao,
            String responsavelEquipe,
            TipoResiduo tipoResiduo) {
        Endereco endereco = new Endereco("44900000", logradouro, "10", bairro);
        SolicitacaoColeta s = SolicitacaoColeta.builder()
                .protocolo(protocolo)
                .morador(morador)
                .enderecoColeta(endereco)
                .status(status)
                .dataSolicitacao(dataSolicitacao)
                .dataAgendada(dataAgendada)
                .dataConclusao(dataConclusao)
                .responsavelEquipe(responsavelEquipe)
                .build();
        s.adicionarItem(ItemColeta.builder()
                .tipoResiduo(tipoResiduo)
                .descricao("Item de teste")
                .quantidade(1)
                .build());
        return s;
    }

    @Test
    @DisplayName("Deve filtrar intervalo de dataSolicitacao sem invadir o dia seguinte à meia-noite")
    void testFiltroIntervaloDataSolicitacaoExato() {
        SolicitacaoColetaFiltroDto filtro = SolicitacaoColetaFiltroDto.builder()
                .dataInicio(LocalDate.of(2026, 11, 15))
                .dataFim(LocalDate.of(2026, 11, 15))
                .tipoData(TipoDataFiltro.DATA_SOLICITACAO)
                .build();

        Page<SolicitacaoColeta> pagina = solicitacaoRepository.findAll(
                SolicitacaoColetaSpecification.comFiltro(filtro),
                PageRequest.of(0, 10)
        );

        assertEquals(1, pagina.getTotalElements());
        assertEquals("CV-20261115-BBB222", pagina.getContent().get(0).getProtocolo());
    }

    @Test
    @DisplayName("Deve filtrar por DATA_AGENDADA e DATA_CONCLUSAO")
    void testFiltroPorDataAgendadaEConclusao() {
        SolicitacaoColetaFiltroDto filtroAgendada = SolicitacaoColetaFiltroDto.builder()
                .dataInicio(LocalDate.of(2026, 11, 19))
                .dataFim(LocalDate.of(2026, 11, 21))
                .tipoData(TipoDataFiltro.DATA_AGENDADA)
                .build();

        Page<SolicitacaoColeta> agendadas = solicitacaoRepository.findAll(
                SolicitacaoColetaSpecification.comFiltro(filtroAgendada),
                PageRequest.of(0, 10)
        );
        assertEquals(1, agendadas.getTotalElements());
        assertEquals("CV-20261110-AAA111", agendadas.getContent().get(0).getProtocolo());

        SolicitacaoColetaFiltroDto filtroConclusao = SolicitacaoColetaFiltroDto.builder()
                .dataInicio(LocalDate.of(2026, 11, 18))
                .dataFim(LocalDate.of(2026, 11, 18))
                .tipoData(TipoDataFiltro.DATA_CONCLUSAO)
                .build();

        Page<SolicitacaoColeta> concluidas = solicitacaoRepository.findAll(
                SolicitacaoColetaSpecification.comFiltro(filtroConclusao),
                PageRequest.of(0, 10)
        );
        assertEquals(1, concluidas.getTotalElements());
        assertEquals("CV-20261115-BBB222", concluidas.getContent().get(0).getProtocolo());
    }

    @Test
    @DisplayName("Deve combinar bairro, tipoResiduo via EXISTS e termo com equipe sem duplicar resultados")
    void testFiltroCombinadoSemDuplicacao() {
        SolicitacaoColetaFiltroDto filtro = SolicitacaoColetaFiltroDto.builder()
                .bairro("Centro")
                .tipoResiduo(TipoResiduo.MOVEIS)
                .termo("Equipe Norte")
                .build();

        Page<SolicitacaoColeta> pagina = solicitacaoRepository.findAll(
                SolicitacaoColetaSpecification.comFiltro(filtro),
                PageRequest.of(0, 10)
        );

        assertEquals(1, pagina.getTotalElements());
        assertEquals("CV-20261110-AAA111", pagina.getContent().get(0).getProtocolo());
    }

    @Test
    @DisplayName("Deve agregar estatísticas por status, resíduo e bairro filtrando por período")
    void testAgregacoesNoPeriodo() {
        LocalDate inicio = LocalDate.of(2026, 11, 15);
        LocalDate fim = LocalDate.of(2026, 11, 16);

        List<Object[]> porStatus = solicitacaoRepository.countSolicitacoesByStatusNoPeriodo(
                inicio, fim, TipoDataFiltro.DATA_SOLICITACAO);
        List<Object[]> porResiduo = solicitacaoRepository.countSolicitacoesByTipoResiduoNoPeriodo(
                inicio, fim, TipoDataFiltro.DATA_SOLICITACAO);
        List<Object[]> porBairro = solicitacaoRepository.countSolicitacoesByBairroNoPeriodo(
                inicio, fim, TipoDataFiltro.DATA_SOLICITACAO);

        assertEquals(2, porStatus.size());
        assertEquals(2, porResiduo.size());
        assertEquals(2, porBairro.size());
    }
}
