package br.com.ifba.usuario.repository;

import br.com.ifba.usuario.entity.TokenRecuperacaoSenha;
import br.com.ifba.usuario.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TokenRecuperacaoSenhaIRepository extends JpaRepository<TokenRecuperacaoSenha, Long> {

    /** Códigos ainda não usados nem invalidados do usuário. */
    List<TokenRecuperacaoSenha> findByUsuarioAndUsadoEmIsNull(Usuario usuario);
}
