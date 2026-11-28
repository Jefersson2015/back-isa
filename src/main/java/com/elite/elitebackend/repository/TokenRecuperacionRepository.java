package com.elite.elitebackend.repository;

import com.elite.elitebackend.model.TokenRecuperacion;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface TokenRecuperacionRepository
        extends JpaRepository<TokenRecuperacion, Integer> {

    Optional<TokenRecuperacion> findByUsuarioId(Integer idUsuario);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<TokenRecuperacion> findByTokenHash(String tokenHash);
}