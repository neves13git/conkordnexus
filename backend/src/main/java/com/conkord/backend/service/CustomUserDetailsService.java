package com.conkord.backend.service;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.conkord.backend.model.User;
import com.conkord.backend.repository.UserRepository;
import com.conkord.backend.security.CustomUserDetails;

/**
 * Serviço para carregar detalhes de utilizadores da base de dados.
 */
@Service
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public CustomUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("Utilizador não encontrado: " + username));

        return new CustomUserDetails(
                user.getUuid(),
                user.getUsername(),
                user.getPassword(),
                user.getRole(),
                true  // Todos os utilizadores registados estão ativos
        );
    }
}
