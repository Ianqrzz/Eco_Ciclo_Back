package br.com.ifba.usuario.controller;

import br.com.ifba.usuario.dto.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;

public interface UsuarioIController {

    ResponseEntity<UsuarioGetResponseDto> save(UsuarioPostRequestDto usuarioPost);
    ResponseEntity<Page<UsuarioGetResponseDto>> findAll(Pageable pageable);
    ResponseEntity<UsuarioGetResponseDto> findById(Long id);
    ResponseEntity<UsuarioGetResponseDto> update(Long id, UsuarioPutRequestDto usuarioPut);
    ResponseEntity<Void> delete(Long id);
    ResponseEntity<UsuarioLoginResponseDto> login(UsuarioLoginRequestDto loginRequest);
    ResponseEntity<Void> atualizarSenha(Long id, UsuarioAtualizarSenhaDto senhaDto);
    ResponseEntity<Void> solicitarRecuperacaoSenha(RecuperarSenhaRequestDto dto);
    ResponseEntity<Void> validarCodigoRecuperacao(ValidarCodigoRecuperacaoDto dto);
    ResponseEntity<Void> redefinirSenha(RedefinirSenhaRequestDto dto);
}