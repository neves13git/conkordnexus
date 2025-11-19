package com.conkord.backend.security;

import java.io.IOException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Filtro JWT que intercepta todas as requisições e valida o token.
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    @Autowired
    private JwtUtil jwtUtil;
    
    @Autowired
    private com.conkord.backend.service.UserService userService;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        
        String uuid = null;
        String jwt = null;

        // 1. Tentar extrair token do cookie (prioritário)
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if ("jwt_token".equals(cookie.getName())) {
                    jwt = cookie.getValue();
                    break;
                }
            }
        }

        // 2. Fallback: Tentar extrair token do header Authorization (compatibilidade)
        if (jwt == null) {
            final String authorizationHeader = request.getHeader("Authorization");
            if (authorizationHeader != null && authorizationHeader.startsWith("Bearer ")) {
                jwt = authorizationHeader.substring(7);
            }
        }

        // Extrair UUID do token
        if (jwt != null) {
            try {
                uuid = jwtUtil.extractUuid(jwt);
            } catch (Exception e) {
                logger.error("Erro ao extrair UUID do token JWT: " + e.getMessage());
            }
        }

        // Validar token e configurar autenticação
        if (uuid != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            // Carregar utilizador por UUID
            com.conkord.backend.model.User user = userService.findByUuid(uuid);
            
            if (user != null) {
                UserDetails userDetails = new CustomUserDetails(
                    user.getUuid(),
                    user.getUsername(),
                    user.getPassword(),
                    user.getRole(),
                    true
                );

                if (jwtUtil.validateToken(jwt, uuid)) {
                    UsernamePasswordAuthenticationToken authenticationToken = 
                        new UsernamePasswordAuthenticationToken(
                            userDetails, 
                            null, 
                            userDetails.getAuthorities()
                        );
                        
                    authenticationToken.setDetails(
                        new WebAuthenticationDetailsSource().buildDetails(request)
                    );
                    
                    SecurityContextHolder.getContext().setAuthentication(authenticationToken);
                }
            }
        }
        
        filterChain.doFilter(request, response);
    }
}
