/**
 * Script de migração: localStorage → HttpOnly Cookies
 * 
 * Este script converte todas as referências de localStorage JWT para o novo sistema de cookies.
 * Execute este script uma vez em cada página HTML para fazer a migração.
 */

(function() {
    // Migrar token existente de localStorage para cookie (uma única vez)
    const oldToken = localStorage.getItem('jwt_token');
    if (oldToken && !document.cookie.includes('jwt_token=')) {
        console.warn('⚠️ Token JWT detectado em localStorage. Este método está descontinuado.');
        console.warn('Por favor, faça logout e login novamente para usar cookies seguras.');
        console.warn('localStorage será limpo em 5 segundos...');
        
        setTimeout(() => {
            // Limpar tokens antigos
            localStorage.removeItem('jwt_token');
            alert('🔐 Sistema de autenticação atualizado!\n\nPor favor, faça login novamente para usar o novo sistema seguro com cookies HttpOnly.');
            window.location.href = '/login.html';
        }, 5000);
    }
    
    // Sobrescrever métodos de localStorage para avisar sobre uso incorreto
    const originalSetItem = localStorage.setItem;
    localStorage.setItem = function(key, value) {
        if (key === 'jwt_token') {
            console.error('🚫 ERRO: Não armazene JWT em localStorage! Use cookies HttpOnly.');
            throw new Error('Token JWT não deve ser armazenado em localStorage por razões de segurança.');
        }
        return originalSetItem.apply(this, arguments);
    };
})();
