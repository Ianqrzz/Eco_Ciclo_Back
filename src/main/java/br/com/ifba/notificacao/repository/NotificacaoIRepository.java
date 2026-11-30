package br.com.ifba.notificacao.repository;

import br.com.ifba.notificacao.entity.Notificacao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface NotificacaoIRepository extends JpaRepository<Notificacao, Long> {
    List<Notificacao> findByDestinatarioIdOrderByCriadaEmDesc(Long usuarioId);
    long countByDestinatarioIdAndLidaFalse(Long usuarioId);
}