package br.com.ifba.usuario.service;

import br.com.ifba.usuario.entity.Usuario;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface UsuarioIService {

    Usuario save(Usuario usuario);
    Page<Usuario> findAll(Pageable pageable);
    Usuario update(Long id,Usuario usuario);
    void delete(Long id);
    Usuario findById(Long id);
    Usuario autenticar(String email, String senha);
    void atualizarSenha(Long id, String senha);

    /** Gera um código de 6 dígitos e envia por e-mail. Não informa se o e-mail existe. */
    void solicitarRecuperacaoSenha(String email);

    /** Confere o código sem consumi-lo. Lança BusinessException se for inválido ou expirado. */
    void validarCodigoRecuperacao(String email, String codigo);

    /** Confere o código, troca a senha e invalida o código. */
    void redefinirSenha(String email, String codigo, String novaSenha);
}
