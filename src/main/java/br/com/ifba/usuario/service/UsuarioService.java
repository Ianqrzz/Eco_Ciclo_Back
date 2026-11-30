package br.com.ifba.usuario.service;


import br.com.ifba.infraestructure.exception.BusinessException;
import br.com.ifba.usuario.entity.TokenRecuperacaoSenha;
import br.com.ifba.usuario.entity.Usuario;
import br.com.ifba.usuario.repository.TokenRecuperacaoSenhaIRepository;
import br.com.ifba.usuario.repository.UsuarioIRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

@Service
public class UsuarioService implements UsuarioIService{

    //provavelmente vou ter que mudar o jeito que essa classe funciona por causa da herança de morador e etc.

    private static final Logger logger = LoggerFactory.getLogger(UsuarioService.class);

    private static final int MAX_TENTATIVAS = 5;
    private static final int JANELA_TENTATIVAS_MINUTOS = 10;
    private static final int TEMPO_BLOQUEIO_MINUTOS = 15;

    // Recuperação de senha
    static final int CODIGO_VALIDADE_MINUTOS = 15;
    static final int MAX_TENTATIVAS_CODIGO = 5;
    static final String MENSAGEM_CODIGO_INVALIDO = "Código inválido ou expirado. Solicite um novo código.";
    private static final SecureRandom GERADOR_CODIGO = new SecureRandom();

    @Autowired
    private UsuarioIRepository usuarioIRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TokenRecuperacaoSenhaIRepository tokenRecuperacaoRepository;

    @Autowired
    private JavaMailSender mailSender;

    @Value("${spring.mail.username:no-reply@ecociclo.com.br}")
    private String remetenteEmail;

    @Override
    public Usuario save(Usuario usuario) {

        //criptografa a senha usando Hash unilateral
        // quando for verificar se a senha é a mesma ele vai usar o mesmo metodo de criptografia e vê se da match
        String senhaCriptografada = passwordEncoder.encode(usuario.getSenhaHash());
        usuario.setSenhaHash(senhaCriptografada);
        logger.info("iniciando o metodo save");
        return usuarioIRepository.save(usuario);
    }

    @Override
    public Page<Usuario> findAll(Pageable pageable) {

        return usuarioIRepository.findAll(pageable);
    }

    @Override
    public Usuario update(Long id, Usuario usuario) {

        Usuario usuarioExistente = usuarioIRepository.findById(id).orElseThrow(() ->new BusinessException("Usuario não encontrado"));

        usuarioExistente.setNome(usuario.getNome());
        usuarioExistente.setEmail(usuario.getEmail());

        Usuario usuarioAtualizado = usuarioIRepository.save(usuarioExistente);
        logger.info("usuario atualizado com sucesso");

        return usuarioAtualizado;
    }

    @Override
    public void delete(Long id) {

        usuarioIRepository.deleteById(id);
        logger.info("usuario deletado com sucesso");
    }

    @Override
    public Usuario findById(Long id) {
        return usuarioIRepository.findById(id).orElseThrow(() -> new BusinessException("Usuario não encontrado"));
    }

    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public Usuario autenticar(String email, String senha) {
        Usuario usuario = usuarioIRepository.findByEmail(email)
                .orElseThrow(() -> new BusinessException("E-mail ou senha inválidos."));

        LocalDateTime agora = LocalDateTime.now();


        if (usuario.getBloqueadoAte() != null) {
            if (agora.isBefore(usuario.getBloqueadoAte())) {
                long minutosRestantes = Duration.between(agora, usuario.getBloqueadoAte()).toMinutes() + 1;
                throw new BusinessException("Conta bloqueada temporariamente. Tente novamente em " + minutosRestantes + " minuto(s).");
            } else {

                usuario.setBloqueadoAte(null);
            }
        }


        if (passwordEncoder.matches(senha, usuario.getSenhaHash())) {

            usuario.setTentativasFalhas(0);
            usuario.setPrimeiraTentativaFalha(null);
            usuario.setBloqueadoAte(null);
            usuarioIRepository.save(usuario);

            logger.info("Login realizado com sucesso para: {}", email);
            return usuario;
        }


        // registrarTentativaFalha sempre lanca BusinessException
        registrarTentativaFalha(usuario, agora);
        return null;
    }

    private void registrarTentativaFalha(Usuario usuario, LocalDateTime agora) {
        boolean janelaExpirada = usuario.getPrimeiraTentativaFalha() == null ||
                agora.isAfter(usuario.getPrimeiraTentativaFalha().plusMinutes(JANELA_TENTATIVAS_MINUTOS));

        if (janelaExpirada) {
            usuario.setPrimeiraTentativaFalha(agora);
            usuario.setTentativasFalhas(1);
        } else {

            usuario.setTentativasFalhas(usuario.getTentativasFalhas() + 1);
        }


        if (usuario.getTentativasFalhas() >= MAX_TENTATIVAS) {
            usuario.setBloqueadoAte(agora.plusMinutes(TEMPO_BLOQUEIO_MINUTOS));
            usuario.setTentativasFalhas(0);
            usuario.setPrimeiraTentativaFalha(null);
            usuarioIRepository.save(usuario);

            logger.warn("Usuário {} bloqueado por {} minutos após excesso de tentativas.", usuario.getEmail(), TEMPO_BLOQUEIO_MINUTOS);
            throw new BusinessException("Limite de tentativas excedido. Usuário bloqueado por 15 minutos.");
        }

        usuarioIRepository.save(usuario);
        int restantes = MAX_TENTATIVAS - usuario.getTentativasFalhas();
        throw new BusinessException("E-mail ou senha inválidos. Tentativas restantes: " + restantes);
    }

    @Override
    public void atualizarSenha(Long id, String novaSenha) {
        Usuario usuario = findById(id);
        usuario.setSenhaHash(passwordEncoder.encode(novaSenha));
        usuarioIRepository.save(usuario);
        logger.info("Senha atualizada com sucesso para o usuário: {}", id);
    }

    /* ======================================================================
     * Recuperação de senha por código de 6 dígitos enviado por e-mail
     * ====================================================================== */

    @Override
    @Transactional
    public void solicitarRecuperacaoSenha(String email) {
        String emailNormalizado = email == null ? "" : email.trim();
        Usuario usuario = usuarioIRepository.findByEmail(emailNormalizado).orElse(null);

        // Não revela se o e-mail existe: a resposta do endpoint é a mesma nos dois casos.
        if (usuario == null) {
            logger.info("Recuperação de senha pedida para e-mail não cadastrado.");
            return;
        }

        LocalDateTime agora = LocalDateTime.now();

        // Só o código mais recente vale: os anteriores são invalidados.
        List<TokenRecuperacaoSenha> ativos = tokenRecuperacaoRepository.findByUsuarioAndUsadoEmIsNull(usuario);
        ativos.forEach(t -> t.setUsadoEm(agora));
        tokenRecuperacaoRepository.saveAll(ativos);

        String codigo = String.format("%06d", GERADOR_CODIGO.nextInt(1_000_000));

        TokenRecuperacaoSenha token = new TokenRecuperacaoSenha();
        token.setUsuario(usuario);
        token.setCodigoHash(passwordEncoder.encode(codigo));
        token.setCriadoEm(agora);
        token.setExpiraEm(agora.plusMinutes(CODIGO_VALIDADE_MINUTOS));
        token.setTentativas(0);
        tokenRecuperacaoRepository.save(token);

        enviarEmailCodigo(usuario, codigo);
        logger.info("Código de recuperação gerado para o usuário {}", usuario.getId());
    }

    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public void validarCodigoRecuperacao(String email, String codigo) {
        buscarTokenValido(email, codigo);
    }

    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public void redefinirSenha(String email, String codigo, String novaSenha) {
        TokenRecuperacaoSenha token = buscarTokenValido(email, codigo);
        Usuario usuario = token.getUsuario();

        usuario.setSenhaHash(passwordEncoder.encode(novaSenha));
        // Quem provou ser dono do e-mail também sai do bloqueio por tentativas de login.
        usuario.setTentativasFalhas(0);
        usuario.setPrimeiraTentativaFalha(null);
        usuario.setBloqueadoAte(null);
        usuarioIRepository.save(usuario);

        token.setUsadoEm(LocalDateTime.now());
        tokenRecuperacaoRepository.save(token);

        logger.info("Senha redefinida por código de recuperação para o usuário {}", usuario.getId());
    }

    /**
     * Retorna o código ativo mais recente se ele bater com o informado.
     * Todos os casos de falha usam a mesma mensagem, para não revelar detalhes.
     * Um código errado conta tentativa; ao atingir o limite, o código é encerrado.
     */
    private TokenRecuperacaoSenha buscarTokenValido(String email, String codigo) {
        String emailNormalizado = email == null ? "" : email.trim();
        Usuario usuario = usuarioIRepository.findByEmail(emailNormalizado)
                .orElseThrow(() -> new BusinessException(MENSAGEM_CODIGO_INVALIDO));

        TokenRecuperacaoSenha token = tokenRecuperacaoRepository.findByUsuarioAndUsadoEmIsNull(usuario).stream()
                .max(Comparator.comparing(TokenRecuperacaoSenha::getCriadoEm))
                .orElseThrow(() -> new BusinessException(MENSAGEM_CODIGO_INVALIDO));

        LocalDateTime agora = LocalDateTime.now();

        if (agora.isAfter(token.getExpiraEm()) || token.getTentativas() >= MAX_TENTATIVAS_CODIGO) {
            token.setUsadoEm(agora);
            tokenRecuperacaoRepository.save(token);
            throw new BusinessException(MENSAGEM_CODIGO_INVALIDO);
        }

        if (codigo == null || !passwordEncoder.matches(codigo, token.getCodigoHash())) {
            token.setTentativas(token.getTentativas() + 1);
            if (token.getTentativas() >= MAX_TENTATIVAS_CODIGO) {
                token.setUsadoEm(agora);
                logger.warn("Código de recuperação do usuário {} encerrado por excesso de tentativas.", usuario.getId());
            }
            tokenRecuperacaoRepository.save(token);
            throw new BusinessException(MENSAGEM_CODIGO_INVALIDO);
        }

        return token;
    }

    private void enviarEmailCodigo(Usuario usuario, String codigo) {
        try {
            SimpleMailMessage mensagem = new SimpleMailMessage();
            mensagem.setFrom(remetenteEmail);
            mensagem.setTo(usuario.getEmail());
            mensagem.setSubject("EcoCiclo - Código para redefinir sua senha");
            mensagem.setText("""
                    Olá, %s!

                    Seu código para redefinir a senha do EcoCiclo é: %s

                    Ele vale por %d minutos. Se você não pediu a troca de senha, ignore este e-mail.

                    EcoCiclo • Gestão Inteligente de Coleta Verde
                    """.formatted(usuario.getNome(), codigo, CODIGO_VALIDADE_MINUTOS));
            mailSender.send(mensagem);
        } catch (Exception ex) {
            // A falha é só registrada: a resposta ao cliente não pode mudar conforme o e-mail existe ou não.
            logger.error("Falha ao enviar e-mail de recuperação de senha para o usuário {}: {}", usuario.getId(), ex.getMessage());
        }
    }
}
