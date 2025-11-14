package com.conkord.backend.service;

import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.conkord.backend.security.CustomUserDetails;

/**
 * Serviço para carregar detalhes de usuários.
 * 
 * NOTA: Esta é uma implementação simples em memória para demonstração.
 * Em produção, conectar a uma tabela de usuários no banco de dados.
 */
@Service
public class CustomUserDetailsService implements UserDetailsService {

    @Autowired
    private PasswordEncoder passwordEncoder;

    // Usuários em memória (para demonstração)
    // Em produção, buscar de uma tabela User no PostgreSQL
    private Map<String, String> users = null;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        // Inicializar usuários padrão na primeira chamada
        if (users == null) {
            users = new HashMap<>();
            // Password: "admin123"
            users.put("admin", passwordEncoder.encode("admin123"));
            // Password: "user123"
            users.put("user", passwordEncoder.encode("user123"));
        }

        String password = users.get(username);
        if (password == null) {
            throw new UsernameNotFoundException("Usuário não encontrado: " + username);
        }

        return new CustomUserDetails(username, password, true);
    }

    /**
     * Método para criar novos usuários (para uso futuro).
     */
    public void createUser(String username, String password) {
        users.put(username, passwordEncoder.encode(password));
    }
}
