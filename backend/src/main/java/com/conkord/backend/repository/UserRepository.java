package com.conkord.backend.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.conkord.backend.model.User;

public interface UserRepository extends JpaRepository<User, String> {
    
    /**
     * Busca utilizador por username.
     */
    Optional<User> findByUsername(String username);
    
    /**
     * Verifica se username já existe.
     */
    boolean existsByUsername(String username);
    
    /**
     * Verifica se email já existe.
     */
    boolean existsByEmail(String email);
}
