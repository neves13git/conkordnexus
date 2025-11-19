/**
 * Utilitários de autenticação usando cookies HttpOnly seguras.
 * 
 * IMPORTANTE: O token JWT é armazenado em cookie HttpOnly e NÃO é acessível via JavaScript.
 * Isso protege contra ataques XSS (Cross-Site Scripting).
 */

const AuthUtils = {
    /**
     * Realiza login e define cookie HttpOnly automaticamente.
     */
    async login(username, password) {
        const response = await fetch('/auth/login', {
            method: 'POST',
            headers: {
                'Content-Type': 'application/json'
            },
            credentials: 'include', // IMPORTANTE: Envia cookies
            body: JSON.stringify({ username, password })
        });

        if (!response.ok) {
            const error = await response.text();
            throw new Error(error || 'Erro ao fazer login');
        }

        const data = await response.json();
        
        // Guardar informações do utilizador (não-sensíveis) em localStorage
        localStorage.setItem('username', data.username);
        localStorage.setItem('token_expiry', Date.now() + (data.expiresIn * 1000));
        
        return data;
    },

    /**
     * Realiza logout e limpa o cookie JWT.
     */
    async logout() {
        try {
            await fetch('/auth/logout', {
                method: 'POST',
                credentials: 'include'
            });
        } catch (error) {
            console.error('Erro ao fazer logout:', error);
        }
        
        // Limpar localStorage
        localStorage.clear();
    },

    /**
     * Verifica se o utilizador está autenticado (verificando expiry).
     */
    isAuthenticated() {
        const expiry = localStorage.getItem('token_expiry');
        if (!expiry) return false;
        
        return Date.now() < parseInt(expiry);
    },

    /**
     * Obtém o nome do utilizador guardado.
     */
    getUsername() {
        return localStorage.getItem('username');
    },

    /**
     * Faz uma requisição autenticada (cookie é enviado automaticamente).
     */
    async fetch(url, options = {}) {
        const defaultOptions = {
            credentials: 'include', // Envia cookies automaticamente
            headers: {
                'Content-Type': 'application/json',
                ...(options.headers || {})
            }
        };

        const response = await fetch(url, { ...defaultOptions, ...options });

        // Se receber 401, significa que o token expirou
        if (response.status === 401) {
            await this.logout();
            window.location.href = '/login.html';
            throw new Error('Sessão expirada');
        }

        return response;
    },

    /**
     * Redireciona para login se não estiver autenticado.
     */
    requireAuth() {
        if (!this.isAuthenticated()) {
            window.location.href = '/login.html';
            return false;
        }
        return true;
    },

    /**
     * Redireciona para dashboard se já estiver autenticado.
     */
    redirectIfAuthenticated() {
        if (this.isAuthenticated()) {
            window.location.href = '/dashboard.html';
            return true;
        }
        return false;
    }
};

// Exportar para uso global
window.AuthUtils = AuthUtils;
