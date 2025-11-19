package com.conkord.backend.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.conkord.backend.dto.RegisterRequest;
import com.conkord.backend.dto.RegisterResponse;
import com.conkord.backend.model.User;
import com.conkord.backend.repository.UserRepository;

@Service
public class UserService {

    private static final Logger logger = LoggerFactory.getLogger(UserService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * Regista um novo utilizador.
     */
    @Transactional
    public RegisterResponse registerUser(RegisterRequest request) {
        logger.info("Registering new user: {}", request.username());

        // Validar se username já existe
        if (userRepository.existsByUsername(request.username())) {
            throw new IllegalArgumentException("Username já está em uso");
        }

        // Validar se email já existe (se fornecido)
        if (request.email() != null && !request.email().isBlank() 
                && userRepository.existsByEmail(request.email())) {
            throw new IllegalArgumentException("Email já está em uso");
        }

        // Criar novo utilizador
        User user = new User();
        user.setUsername(request.username());
        user.setPassword(passwordEncoder.encode(request.password()));  // Encriptar password
        user.setEmail(request.email());
        user.setRole("USER");  // Role padrão

        User savedUser = userRepository.save(user);
        logger.info("User registered successfully: {} with UUID: {}", savedUser.getUsername(), savedUser.getUuid());

        return new RegisterResponse(
                savedUser.getUuid(),
                savedUser.getUsername(),
                savedUser.getEmail(),
                savedUser.getRole(),
                "Utilizador registado com sucesso"
        );
    }

    /**
     * Busca utilizador por username.
     */
    public User findByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElse(null);
    }
    
    /**
     * Busca utilizador por UUID.
     */
    public User findByUuid(String uuid) {
        return userRepository.findById(uuid)
                .orElse(null);
    }
}
