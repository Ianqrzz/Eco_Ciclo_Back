package br.com.ifba.infraestructure.seed;

import br.com.ifba.endereco.entity.Endereco;
import br.com.ifba.morador.entity.Morador;
import br.com.ifba.morador.repository.MoradorIRepository;
import br.com.ifba.solicitacao.entity.ItemColeta;
import br.com.ifba.solicitacao.entity.SolicitacaoColeta;
import br.com.ifba.solicitacao.entity.StatusSolicitacao;
import br.com.ifba.solicitacao.entity.TipoResiduo;
import br.com.ifba.solicitacao.repository.SolicitacaoColetaIRepository;
import br.com.ifba.usuario.entity.Perfil;
import br.com.ifba.usuario.entity.Usuario;
import br.com.ifba.usuario.repository.UsuarioIRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
public class TestUserSeeder implements CommandLineRunner {

    private static final Logger logger = LoggerFactory.getLogger(TestUserSeeder.class);

    private final UsuarioIRepository usuarioRepository;
    private final MoradorIRepository moradorRepository;
    private final SolicitacaoColetaIRepository solicitacaoColetaRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(String... args) {
        criarUsuarioPrefeituraSeNecessario();
        Morador ana = criarOuObterMorador("Ana Silva (Cidadã)", "ana@exemplo.com", "74988776655");
        Morador carlos = criarOuObterMorador("Carlos Mendes", "carlos@exemplo.com", "74999112233");
        Morador juliana = criarOuObterMorador("Juliana Oliveira", "juliana@exemplo.com", "74999445566");
        criarSolicitacoesDeTesteSeNecessario(ana, carlos, juliana);
    }

    private void criarUsuarioPrefeituraSeNecessario() {
        String email = "prefeitura@irece.ba.gov.br";
        usuarioRepository.findByEmail(email).ifPresentOrElse(
                u -> {
                    if (u.getPerfil() != Perfil.EQUIPE_MUNICIPAL) {
                        u.setPerfil(Perfil.EQUIPE_MUNICIPAL);
                        usuarioRepository.save(u);
                        logger.info("Perfil do usuário da prefeitura atualizado para EQUIPE_MUNICIPAL: {}", email);
                    } else {
                        logger.info("Conta de teste da prefeitura pronta: {}", email);
                    }
                },
                () -> {
                    Usuario usuario = new Usuario();
                    usuario.setNome("Equipe Municipal de Irecê");
                    usuario.setEmail(email);
                    usuario.setSenhaHash(passwordEncoder.encode("Ecociclo@2026"));
                    usuario.setPerfil(Perfil.EQUIPE_MUNICIPAL);
                    usuarioRepository.save(usuario);
                    logger.info("Conta de teste da prefeitura criada com sucesso: {}", email);
                }
        );
    }

    private Morador criarOuObterMorador(String nome, String email, String telefone) {
        return usuarioRepository.findByEmail(email)
                .filter(Morador.class::isInstance)
                .map(Morador.class::cast)
                .orElseGet(() -> {
                    Morador morador = new Morador();
                    morador.setNome(nome);
                    morador.setEmail(email);
                    morador.setSenhaHash(passwordEncoder.encode("Ecociclo@2026"));
                    morador.setPerfil(Perfil.MORADOR);
                    morador.setTelefone(telefone);
                    Morador salvo = moradorRepository.save(morador);
                    logger.info("Conta de teste do cidadão criada com sucesso: {}", email);
                    return salvo;
                });
    }

    private void criarSolicitacoesDeTesteSeNecessario(Morador ana, Morador carlos, Morador juliana) {
        if (solicitacaoColetaRepository.count() > 0) {
            return;
        }

        LocalDateTime agora = LocalDateTime.now().withSecond(0).withNano(0);

        List<SolicitacaoColeta> amostras = List.of(
                novaSolicitacao("CV-TESTE-001", ana, "Centro", "Rua Caraíbas", "120",
                        StatusSolicitacao.PENDENTE, agora.minusHours(2), null, null, null,
                        TipoResiduo.MOVEIS, "Sofá de 3 lugares em bom estado estrutural", 1, null,
                        "Portão verde próximo à praça."),

                novaSolicitacao("CV-TESTE-002", carlos, "São José", "Av. Tertuliano Cambuí", "450",
                        StatusSolicitacao.PENDENTE, agora.minusHours(5), null, null, null,
                        TipoResiduo.ENTULHO_REFORMA, "Restos de piso cerâmico ensacados", 8, 0.8,
                        "Sacos na calçada."),

                novaSolicitacao("CV-TESTE-003", juliana, "Félix", "Rua Senhor do Bonfim", "78",
                        StatusSolicitacao.EM_ANALISE, agora.minusDays(1), null, null, null,
                        TipoResiduo.ELETRODOMESTICOS, "Geladeira duplex sem funcionar", 1, null,
                        "Disponível no período da tarde."),

                novaSolicitacao("CV-TESTE-004", ana, "Recanto das Árvores", "Rua das Acácias", "35",
                        StatusSolicitacao.ACEITA, agora.minusDays(2), null, null, null,
                        TipoResiduo.ELETRONICOS, "Monitor antigo, teclado e cabos", 4, null,
                        "Tudo separado em caixa."),

                novaSolicitacao("CV-TESTE-005", carlos, "Centro", "Praça Clériston Andrade", "15",
                        StatusSolicitacao.AGENDADA, agora.minusDays(3), agora.plusHours(3), null,
                        "Caminhão 01 - Rota Centro",
                        TipoResiduo.RECICLAVEIS, "Caixas de papelão e garrafas PET", 12, null,
                        "Recolher pela entrada lateral."),

                novaSolicitacao("CV-TESTE-006", juliana, "Novo Horizonte", "Rua Bahia", "210",
                        StatusSolicitacao.AGENDADA, agora.minusDays(4), agora.plusDays(1).withHour(9), null,
                        "Equipe Sul - Caminhão 02",
                        TipoResiduo.MOVEIS, "Guarda-roupa desmontado", 1, null,
                        "Madeira amarrada em feixes."),

                novaSolicitacao("CV-TESTE-007", ana, "Paraíso", "Rua São Paulo", "92",
                        StatusSolicitacao.AGENDADA, agora.minusDays(5), agora.plusDays(4).withHour(14), null,
                        "Equipe Leste - Pick-up 03",
                        TipoResiduo.PNEUS, "Pneus de automóvel usados", 4, null,
                        "Sem acúmulo de água."),

                novaSolicitacao("CV-TESTE-008", carlos, "São José", "Rua Castro Alves", "301",
                        StatusSolicitacao.EM_ANDAMENTO, agora.minusDays(2), agora.minusHours(1), null,
                        "Caminhão 01 - Rota Centro",
                        TipoResiduo.ROUPAS, "Sacos com roupas e calçados para doação", 6, null,
                        "Entregar na portaria."),

                novaSolicitacao("CV-TESTE-009", juliana, "Centro", "Rua Rio Branco", "88",
                        StatusSolicitacao.CONCLUIDA, agora.minusDays(6), agora.minusDays(3).withHour(10),
                        agora.minusDays(3).withHour(11), "Equipe Centro - Caminhão 01",
                        TipoResiduo.ELETRODOMESTICOS, "Máquina de lavar antiga", 1, null,
                        "Coleta realizada sem intercorrências."),

                novaSolicitacao("CV-TESTE-010", ana, "Félix", "Av. Primeiro de Janeiro", "512",
                        StatusSolicitacao.CONCLUIDA, agora.minusDays(12), agora.minusDays(9).withHour(15),
                        agora.minusDays(9).withHour(16), "Equipe Norte - Caminhão 04",
                        TipoResiduo.RECICLAVEIS, "Latas de alumínio e plásticos rígidos", 15, null,
                        "Material reciclável limpo."),

                novaSolicitacao("CV-TESTE-011", carlos, "Novo Horizonte", "Rua Sergipe", "44",
                        StatusSolicitacao.CONCLUIDA, agora.minusDays(22), agora.minusDays(18).withHour(8),
                        agora.minusDays(18).withHour(9), "Equipe Sul - Caminhão 02",
                        TipoResiduo.ENTULHO_REFORMA, "Sobras de tijolo e argamassa", 5, 0.5,
                        "Dentro do limite de 1 m³."),

                novaSolicitacao("CV-TESTE-012", juliana, "Paraíso", "Rua Pernambuco", "190",
                        StatusSolicitacao.CANCELADA, agora.minusDays(8), null, null, null,
                        TipoResiduo.MOVEIS, "Mesa de jantar com tampo de vidro", 1, null,
                        "Morador doou o móvel antes da coleta."),

                novaSolicitacao("CV-TESTE-013", ana, "Recanto das Árvores", "Rua dos Ipês", "63",
                        StatusSolicitacao.REJEITADA, agora.minusDays(15), null, null, null,
                        TipoResiduo.ENTULHO_REFORMA, "Resíduos misturados com tinta e solvente", 10, 1.0,
                        "Contém material químico fora do programa."),

                novaSolicitacao("CV-TESTE-014", carlos, "Centro", "Av. Adolfo Moitinho", "275",
                        StatusSolicitacao.CONCLUIDA, agora.minusDays(35), agora.minusDays(32).withHour(10),
                        agora.minusDays(32).withHour(11), "Equipe Centro - Caminhão 01",
                        TipoResiduo.ELETRONICOS, "CPU antiga e impressora", 2, null,
                        "Encaminhado para descarte eletrônico.")
        );

        solicitacaoColetaRepository.saveAll(amostras);
        logger.info("{} solicitações de teste criadas com sucesso.", amostras.size());
    }

    private SolicitacaoColeta novaSolicitacao(
            String protocolo,
            Morador morador,
            String bairro,
            String logradouro,
            String numero,
            StatusSolicitacao status,
            LocalDateTime dataSolicitacao,
            LocalDateTime dataAgendada,
            LocalDateTime dataConclusao,
            String responsavelEquipe,
            TipoResiduo tipoResiduo,
            String descricaoItem,
            int quantidade,
            Double volumeM3,
            String observacao) {

        Endereco endereco = new Endereco("44900000", logradouro, numero, bairro);
        SolicitacaoColeta solicitacao = SolicitacaoColeta.builder()
                .protocolo(protocolo)
                .morador(morador)
                .enderecoColeta(endereco)
                .status(status)
                .dataSolicitacao(dataSolicitacao)
                .dataAgendada(dataAgendada)
                .dataConclusao(dataConclusao)
                .responsavelEquipe(responsavelEquipe)
                .observacoesMorador(status != StatusSolicitacao.REJEITADA && status != StatusSolicitacao.CANCELADA ? observacao : null)
                .motivoCancelamento(status == StatusSolicitacao.CANCELADA ? observacao : null)
                .motivoRejeicao(status == StatusSolicitacao.REJEITADA ? observacao : null)
                .build();

        solicitacao.adicionarItem(ItemColeta.builder()
                .tipoResiduo(tipoResiduo)
                .descricao(descricaoItem)
                .quantidade(quantidade)
                .volumeEstimadoM3(volumeM3)
                .build());

        return solicitacao;
    }
}
