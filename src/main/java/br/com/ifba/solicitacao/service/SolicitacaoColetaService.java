package br.com.ifba.solicitacao.service;

import br.com.ifba.endereco.entity.Endereco;
import br.com.ifba.infraestructure.exception.BusinessException;
import br.com.ifba.morador.entity.Morador;
import br.com.ifba.morador.repository.MoradorIRepository;
import br.com.ifba.notificacao.service.NotificacaoIService;
import br.com.ifba.solicitacao.entity.FotoSolicitacao;
import br.com.ifba.solicitacao.entity.ItemColeta;
import br.com.ifba.solicitacao.entity.SolicitacaoColeta;
import br.com.ifba.solicitacao.entity.StatusSolicitacao;
import br.com.ifba.solicitacao.entity.TipoResiduo;
import br.com.ifba.solicitacao.repository.FotoSolicitacaoIRepository;
import br.com.ifba.solicitacao.repository.SolicitacaoColetaIRepository;
import br.com.ifba.usuario.repository.UsuarioIRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SolicitacaoColetaService implements SolicitacaoColetaIService {

    private static final Logger logger = LoggerFactory.getLogger(SolicitacaoColetaService.class);
    private static final double LIMITE_MAX_ENTULHO_M3 = 1.0;
    private static final Locale LOCALE_BR = Locale.forLanguageTag("pt-BR");
    /** Faixa de CEP do município de Irecê–BA, única área atendida pela coleta. */
    static final int CEP_INICIAL_IRECE = 44900000;
    static final int CEP_FINAL_IRECE = 44909999;
    static final int TAMANHO_MAXIMO_FOTO = 5 * 1024 * 1024;
    static final String JPEG = "image/jpeg";
    static final String PNG = "image/png";

    /** RF09: o morador só cancela antes de a prefeitura aceitar a solicitação. */
    private static final Set<StatusSolicitacao> CANCELAVEIS_PELO_MORADOR =
            EnumSet.of(StatusSolicitacao.PENDENTE, StatusSolicitacao.EM_ANALISE);

    private final SolicitacaoColetaIRepository solicitacaoColetaRepository;
    private final MoradorIRepository moradorRepository;
    private final FotoSolicitacaoIRepository fotoSolicitacaoRepository;
    private final NotificacaoIService notificacaoService;
    private final UsuarioIRepository usuarioRepository;

    @Override
    @Transactional
    public SolicitacaoColeta criarSolicitacao(SolicitacaoColeta solicitacao, Long moradorId,
                                              String fotoContentType, byte[] foto) {
        // Valida a foto antes de gravar qualquer coisa
        String contentType = validarFoto(fotoContentType, foto);

        SolicitacaoColeta salva = criarSolicitacao(solicitacao, moradorId);

        FotoSolicitacao fotoSolicitacao = new FotoSolicitacao(salva, contentType, foto);
        fotoSolicitacaoRepository.save(fotoSolicitacao);

        return salva;
    }

    @Override
    @Transactional(readOnly = true)
    public FotoSolicitacao buscarFoto(Long solicitacaoId) {
        return fotoSolicitacaoRepository.findBySolicitacaoColetaId(solicitacaoId)
                .orElseThrow(() -> new BusinessException("Esta solicitação não possui foto."));
    }

    @Override
    @Transactional
    public SolicitacaoColeta criarSolicitacao(SolicitacaoColeta solicitacao, Long moradorId) {
        logger.info("Iniciando criação de solicitação de coleta para o morador ID: {}", moradorId);

        if (moradorId == null) {
            throw new BusinessException("O identificador do morador é obrigatório.");
        }

        Morador morador = moradorRepository.findById(moradorId)
                .orElseThrow(() -> new BusinessException("Morador não encontrado para o ID: " + moradorId));

        if (solicitacao.getItens() == null || solicitacao.getItens().isEmpty()) {
            throw new BusinessException("A solicitação deve conter ao menos um item para coleta.");
        }

        // Validação da regra de negócio de entulho de reforma (máx 1 m³) e consistência dos itens
        validarItens(solicitacao);

        // Se não foi informado um endereço específico de coleta, adota o endereço padrão do morador
        if (solicitacao.getEnderecoColeta() == null) {
            if (morador.getEndereco() == null) {
                throw new BusinessException("O morador não possui endereço cadastrado e nenhum endereço de coleta foi fornecido.");
            }
            Endereco enderecoPadrao = new Endereco();
            enderecoPadrao.setCep(morador.getEndereco().getCep());
            enderecoPadrao.setLogradouro(morador.getEndereco().getLogradouro());
            enderecoPadrao.setNumero(morador.getEndereco().getNumero());
            enderecoPadrao.setBairro(morador.getEndereco().getBairro());
            solicitacao.setEnderecoColeta(enderecoPadrao);
        }

        validarEnderecoColeta(solicitacao.getEnderecoColeta());

        solicitacao.setMorador(morador);
        solicitacao.setProtocolo(gerarProtocoloUnico());
        solicitacao.setStatus(StatusSolicitacao.PENDENTE);
        solicitacao.setDataSolicitacao(LocalDateTime.now());

        // Associa cada item à solicitação
        for (ItemColeta item : solicitacao.getItens()) {
            item.setSolicitacaoColeta(solicitacao);
        }

        SolicitacaoColeta salva = solicitacaoColetaRepository.save(solicitacao);
        logger.info("Solicitação de coleta criada com sucesso. Protocolo: {}", salva.getProtocolo());

        notificacaoService.notificarPrefeitura(
                salva,
                "Nova Solicitação (#" + salva.getProtocolo() + ")",
                String.format("O cidadão %s abriu uma nova solicitação de coleta (%s).",
                        salva.getMorador().getNome(), salva.getProtocolo()),
                usuarioRepository.findUsuariosPrefeitura()
        );

        return salva;
    }

    @Override
    @Transactional(readOnly = true)
    public SolicitacaoColeta findById(Long id) {
        if (id == null) {
            throw new BusinessException("O identificador da solicitação é obrigatório.");
        }
        return solicitacaoColetaRepository.findById(id)
                .orElseThrow(() -> new BusinessException("Solicitação de coleta não encontrada para o ID: " + id));
    }

    @Override
    @Transactional(readOnly = true)
    public SolicitacaoColeta findByProtocolo(String protocolo) {
        if (protocolo == null || protocolo.isBlank()) {
            throw new BusinessException("O protocolo de busca não pode ser vazio.");
        }
        return solicitacaoColetaRepository.findByProtocolo(protocolo.trim().toUpperCase())
                .orElseThrow(() -> new BusinessException("Solicitação não encontrada para o protocolo: " + protocolo));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SolicitacaoColeta> findByMorador(Long moradorId, Pageable pageable) {
        if (moradorId == null) {
            throw new BusinessException("O identificador do morador é obrigatório.");
        }
        return solicitacaoColetaRepository.findByMoradorId(moradorId, pageable);
    }

    @Override
    @Transactional
    public SolicitacaoColeta cancelarPeloMorador(Long id, Long moradorId, String motivo) {
        SolicitacaoColeta solicitacao = findById(id);

        if (!solicitacao.getMorador().getId().equals(moradorId)) {
            throw new BusinessException("Você não tem permissão para cancelar esta solicitação.");
        }

        if (solicitacao.getStatus().isTerminal()) {
            throw new BusinessException("A solicitação não pode ser cancelada pois já está " + solicitacao.getStatus().getDescricao() + ".");
        }

        if (!CANCELAVEIS_PELO_MORADOR.contains(solicitacao.getStatus())) {
            throw new BusinessException("A solicitação já foi aceita pela prefeitura e não pode mais ser cancelada.");
        }

        solicitacao.setStatus(StatusSolicitacao.CANCELADA);
        solicitacao.setMotivoCancelamento(motivo != null && !motivo.isBlank() ? motivo : "Cancelado pelo morador.");
        logger.info("Solicitação protocolo {} cancelada pelo morador ID {}", solicitacao.getProtocolo(), moradorId);

        SolicitacaoColeta salva = solicitacaoColetaRepository.save(solicitacao);

        notificacaoService.notificarPrefeitura(
                salva,
                "Solicitação Cancelada (#" + salva.getProtocolo() + ")",
                String.format("O cidadão %s cancelou a solicitação %s.",
                        salva.getMorador().getNome(), salva.getProtocolo()),
                usuarioRepository.findUsuariosPrefeitura()
        );

        return salva;
    }

    /**
     * Valida o item da coleta: um único tipo de resíduo por solicitação, quantidade
     * entre 1 e o máximo do tipo e, para entulho de reforma, volume de até 1 m³.
     */
    private void validarItens(SolicitacaoColeta solicitacao) {
        if (solicitacao.getItens().size() > 1) {
            throw new BusinessException("A solicitação deve conter apenas um tipo de resíduo.");
        }

        ItemColeta item = solicitacao.getItens().get(0);
        TipoResiduo tipo = item.getTipoResiduo();

        if (tipo == null) {
            throw new BusinessException("Informe o tipo de resíduo.");
        }
        if (item.getDescricao() == null || item.getDescricao().trim().isBlank()) {
            throw new BusinessException("A descrição do item de resíduo é obrigatória.");
        }

        Integer quantidade = item.getQuantidade();
        if (quantidade == null || quantidade < 1) {
            throw new BusinessException("A quantidade mínima deve ser 1.");
        }
        if (quantidade > tipo.getQuantidadeMaxima()) {
            throw new BusinessException(String.format(
                    "A quantidade máxima para %s é de %d unidades por solicitação.",
                    nomeDoTipo(tipo), tipo.getQuantidadeMaxima()));
        }

        if (tipo == TipoResiduo.ENTULHO_REFORMA) {
            Double volume = item.getVolumeEstimadoM3();
            if (volume == null || volume <= 0.0) {
                throw new BusinessException("Para o resíduo 'Entulho de reforma', é obrigatório informar o volume estimado em m³ (maior que zero).");
            }
            if (volume > LIMITE_MAX_ENTULHO_M3) {
                throw new BusinessException(String.format(LOCALE_BR,
                        "O volume de entulho de reforma (%.2f m³) excede o limite máximo permitido de %.1f m³ por solicitação.",
                        volume, LIMITE_MAX_ENTULHO_M3));
            }
        }
    }

    private static String nomeDoTipo(TipoResiduo tipo) {
        return tipo == TipoResiduo.ENTULHO_REFORMA ? "Entulho de reforma" : tipo.getDescricao();
    }

    /**
     * A coleta só atende Irecê: o CEP precisa ter 8 dígitos e estar na faixa do município.
     * O CEP é gravado só com dígitos.
     */
    private void validarEnderecoColeta(Endereco endereco) {
        String cep = endereco.getCep() == null ? "" : endereco.getCep().replaceAll("\\D", "");
        if (cep.length() != 8) {
            throw new BusinessException("Informe um CEP válido, com 8 dígitos.");
        }
        int numeroCep = Integer.parseInt(cep);
        if (numeroCep < CEP_INICIAL_IRECE || numeroCep > CEP_FINAL_IRECE) {
            throw new BusinessException("No momento, a coleta atende apenas endereços de Irecê (CEP 44900-000 a 44909-999).");
        }
        if (endereco.getLogradouro() == null || endereco.getLogradouro().isBlank()
                || endereco.getBairro() == null || endereco.getBairro().isBlank()) {
            throw new BusinessException("Informe a rua e o bairro da coleta.");
        }
        endereco.setCep(cep);
    }

    /**
     * Aceita só JPG ou PNG de até 5 MB, conferindo também a assinatura do arquivo
     * para não aceitar qualquer arquivo renomeado como imagem.
     */
    private String validarFoto(String contentType, byte[] foto) {
        if (foto == null || foto.length == 0) {
            throw new BusinessException("Adicione uma foto do material.");
        }
        if (foto.length > TAMANHO_MAXIMO_FOTO) {
            throw new BusinessException("A foto deve ter no máximo 5 MB.");
        }
        boolean jpeg = foto.length >= 3
                && (foto[0] & 0xFF) == 0xFF && (foto[1] & 0xFF) == 0xD8 && (foto[2] & 0xFF) == 0xFF;
        boolean png = foto.length >= 8
                && (foto[0] & 0xFF) == 0x89 && foto[1] == 'P' && foto[2] == 'N' && foto[3] == 'G';

        if (JPEG.equals(contentType) && jpeg) {
            return JPEG;
        }
        if (PNG.equals(contentType) && png) {
            return PNG;
        }
        throw new BusinessException("A foto deve ser JPG ou PNG.");
    }

    private String gerarProtocoloUnico() {
        String data = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        String sufixo = UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        return "CV-" + data + "-" + sufixo;
    }
}
