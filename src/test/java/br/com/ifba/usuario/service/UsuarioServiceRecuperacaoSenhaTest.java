package br.com.ifba.usuario.service;

import br.com.ifba.infraestructure.exception.BusinessException;
import br.com.ifba.usuario.entity.Perfil;
import br.com.ifba.usuario.entity.TokenRecuperacaoSenha;
import br.com.ifba.usuario.entity.Usuario;
import br.com.ifba.usuario.repository.TokenRecuperacaoSenhaIRepository;
import br.com.ifba.usuario.repository.UsuarioIRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyIterable;
import static org.mockito.Mockito.*;

/**
 * Sequência da recuperação de senha: solicitar código → validar → redefinir → entrar com a nova senha.
 * Os repositórios são mocks com estado em memória, para o fluxo inteiro rodar sem banco.
 */
@ExtendWith(MockitoExtension.class)
class UsuarioServiceRecuperacaoSenhaTest {

    private static final String EMAIL = "ana@exemplo.com";
    private static final String SENHA_ANTIGA = "Antiga@2026";
    private static final String SENHA_NOVA = "NovaSenha@2026";

    @Mock
    private UsuarioIRepository usuarioRepository;

    @Mock
    private TokenRecuperacaoSenhaIRepository tokenRepository;

    @Mock
    private JavaMailSender mailSender;

    // Hash real (custo baixo para o teste ficar rápido): garante que o código não é salvo em texto puro.
    @Spy
    private PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    @InjectMocks
    private UsuarioService usuarioService;

    /** "Tabela" de códigos em memória usada pelos mocks do repositório. */
    private final List<TokenRecuperacaoSenha> tokens = new ArrayList<>();

    private Usuario usuario;

    @BeforeEach
    void setUp() {
        usuario = new Usuario();
        usuario.setId(1L);
        usuario.setNome("Ana");
        usuario.setEmail(EMAIL);
        usuario.setPerfil(Perfil.MORADOR);
        usuario.setSenhaHash(passwordEncoder.encode(SENHA_ANTIGA));

        lenient().when(usuarioRepository.findByEmail(EMAIL)).thenReturn(Optional.of(usuario));

        lenient().when(tokenRepository.findByUsuarioAndUsadoEmIsNull(any(Usuario.class)))
                .thenAnswer(inv -> tokens.stream().filter(TokenRecuperacaoSenha::isAtivo).toList());

        lenient().when(tokenRepository.save(any(TokenRecuperacaoSenha.class))).thenAnswer(inv -> {
            TokenRecuperacaoSenha token = inv.getArgument(0);
            if (tokens.stream().noneMatch(t -> t == token)) {
                token.setId((long) tokens.size() + 1);
                tokens.add(token);
            }
            return token;
        });

        lenient().when(tokenRepository.saveAll(anyIterable())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    @DisplayName("Fluxo completo: solicitar, validar, redefinir e entrar com a nova senha")
    void fluxoCompletoDeRecuperacao() {
        // Conta bloqueada por tentativas de login: a recuperação deve liberar.
        usuario.setBloqueadoAte(LocalDateTime.now().plusMinutes(10));

        // 1. Solicitar
        usuarioService.solicitarRecuperacaoSenha(EMAIL);

        String codigo = codigoDoUltimoEmail();
        assertEquals(1, tokens.size());
        TokenRecuperacaoSenha token = tokens.get(0);
        assertNotEquals(codigo, token.getCodigoHash(), "o código não pode ser salvo em texto puro");
        assertTrue(passwordEncoder.matches(codigo, token.getCodigoHash()));
        assertTrue(token.getExpiraEm().isAfter(LocalDateTime.now().plusMinutes(UsuarioService.CODIGO_VALIDADE_MINUTOS - 1)));
        assertTrue(token.isAtivo());

        // 2. Validar: confere sem consumir
        assertDoesNotThrow(() -> usuarioService.validarCodigoRecuperacao(EMAIL, codigo));
        assertTrue(token.isAtivo(), "validar não deve consumir o código");
        assertEquals(0, token.getTentativas());

        // 3. Redefinir
        usuarioService.redefinirSenha(EMAIL, codigo, SENHA_NOVA);

        assertTrue(passwordEncoder.matches(SENHA_NOVA, usuario.getSenhaHash()));
        assertFalse(passwordEncoder.matches(SENHA_ANTIGA, usuario.getSenhaHash()));
        assertNull(usuario.getBloqueadoAte());
        assertEquals(0, usuario.getTentativasFalhas());
        assertFalse(token.isAtivo(), "o código deve ser consumido ao redefinir");

        // Ordem dos acontecimentos
        InOrder ordem = inOrder(tokenRepository, mailSender, usuarioRepository);
        ordem.verify(tokenRepository).findByUsuarioAndUsadoEmIsNull(usuario); // invalida códigos antigos
        ordem.verify(tokenRepository).save(token);                             // grava o novo código
        ordem.verify(mailSender).send(any(SimpleMailMessage.class));           // envia o e-mail
        ordem.verify(usuarioRepository).save(usuario);                         // troca a senha
        ordem.verify(tokenRepository).save(token);                             // consome o código

        // 4. Entrar com a nova senha
        assertSame(usuario, usuarioService.autenticar(EMAIL, SENHA_NOVA));

        // O mesmo código não pode ser usado de novo
        BusinessException erro = assertThrows(BusinessException.class,
                () -> usuarioService.redefinirSenha(EMAIL, codigo, "Outra@2026"));
        assertEquals(UsuarioService.MENSAGEM_CODIGO_INVALIDO, erro.getMessage());
        assertTrue(passwordEncoder.matches(SENHA_NOVA, usuario.getSenhaHash()));
    }

    @Test
    @DisplayName("E-mail não cadastrado: não gera código, não envia e-mail e não dá erro")
    void emailNaoCadastradoNaoRevelaNada() {
        assertDoesNotThrow(() -> usuarioService.solicitarRecuperacaoSenha("ninguem@exemplo.com"));

        verifyNoInteractions(tokenRepository, mailSender);
        assertTrue(tokens.isEmpty());
    }

    @Test
    @DisplayName("Novo pedido invalida o código anterior")
    void novoPedidoInvalidaCodigoAnterior() {
        usuarioService.solicitarRecuperacaoSenha(EMAIL);
        String primeiroCodigo = codigoDoUltimoEmail();

        usuarioService.solicitarRecuperacaoSenha(EMAIL);
        String segundoCodigo = codigoDoUltimoEmail();

        // Chance de 1 em 1 milhão de os dois códigos sorteados serem iguais.
        assumeFalse(primeiroCodigo.equals(segundoCodigo));

        assertEquals(2, tokens.size());
        assertFalse(tokens.get(0).isAtivo());
        assertTrue(tokens.get(1).isAtivo());

        assertThrows(BusinessException.class, () -> usuarioService.validarCodigoRecuperacao(EMAIL, primeiroCodigo));
        assertDoesNotThrow(() -> usuarioService.validarCodigoRecuperacao(EMAIL, segundoCodigo));
    }

    @Test
    @DisplayName("Código errado conta tentativa e o código é encerrado ao atingir o limite")
    void codigoErradoEncerraNoLimiteDeTentativas() {
        usuarioService.solicitarRecuperacaoSenha(EMAIL);
        String codigo = codigoDoUltimoEmail();
        String errado = codigo.equals("000000") ? "111111" : "000000";
        TokenRecuperacaoSenha token = tokens.get(0);

        for (int i = 1; i < UsuarioService.MAX_TENTATIVAS_CODIGO; i++) {
            assertThrows(BusinessException.class, () -> usuarioService.validarCodigoRecuperacao(EMAIL, errado));
        }
        assertEquals(UsuarioService.MAX_TENTATIVAS_CODIGO - 1, token.getTentativas());
        assertTrue(token.isAtivo(), "antes do limite o código ainda vale");

        // Última tentativa errada encerra o código
        assertThrows(BusinessException.class, () -> usuarioService.validarCodigoRecuperacao(EMAIL, errado));
        assertFalse(token.isAtivo());

        // Depois disso nem o código certo funciona
        assertThrows(BusinessException.class, () -> usuarioService.redefinirSenha(EMAIL, codigo, SENHA_NOVA));
        assertTrue(passwordEncoder.matches(SENHA_ANTIGA, usuario.getSenhaHash()));
    }

    @Test
    @DisplayName("Código expirado é rejeitado e a senha não muda")
    void codigoExpiradoERejeitado() {
        usuarioService.solicitarRecuperacaoSenha(EMAIL);
        String codigo = codigoDoUltimoEmail();
        TokenRecuperacaoSenha token = tokens.get(0);
        token.setExpiraEm(LocalDateTime.now().minusMinutes(1));

        BusinessException erro = assertThrows(BusinessException.class,
                () -> usuarioService.redefinirSenha(EMAIL, codigo, SENHA_NOVA));

        assertEquals(UsuarioService.MENSAGEM_CODIGO_INVALIDO, erro.getMessage());
        assertFalse(token.isAtivo());
        assertTrue(passwordEncoder.matches(SENHA_ANTIGA, usuario.getSenhaHash()));
        verify(usuarioRepository, never()).save(any(Usuario.class));
    }

    @Test
    @DisplayName("Validar ou redefinir sem ter pedido código falha com a mensagem genérica")
    void semCodigoSolicitado() {
        BusinessException erro = assertThrows(BusinessException.class,
                () -> usuarioService.validarCodigoRecuperacao(EMAIL, "123456"));
        assertEquals(UsuarioService.MENSAGEM_CODIGO_INVALIDO, erro.getMessage());

        BusinessException erroEmailDesconhecido = assertThrows(BusinessException.class,
                () -> usuarioService.redefinirSenha("ninguem@exemplo.com", "123456", SENHA_NOVA));
        assertEquals(UsuarioService.MENSAGEM_CODIGO_INVALIDO, erroEmailDesconhecido.getMessage());
    }

    @Test
    @DisplayName("Falha no envio do e-mail não quebra a solicitação")
    void falhaNoEmailNaoQuebraSolicitacao() {
        doThrow(new MailSendException("SMTP fora do ar")).when(mailSender).send(any(SimpleMailMessage.class));

        assertDoesNotThrow(() -> usuarioService.solicitarRecuperacaoSenha(EMAIL));
        assertEquals(1, tokens.size());
    }

    /** Lê o código de 6 dígitos do último e-mail enviado. */
    private String codigoDoUltimoEmail() {
        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender, atLeastOnce()).send(captor.capture());
        SimpleMailMessage email = captor.getValue();

        assertArrayEquals(new String[]{EMAIL}, email.getTo());
        Matcher matcher = Pattern.compile("\\b(\\d{6})\\b").matcher(email.getText());
        assertTrue(matcher.find(), "o e-mail deve conter o código de 6 dígitos");
        return matcher.group(1);
    }
}
