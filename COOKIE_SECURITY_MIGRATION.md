# Migração para Cookies HttpOnly Seguras - Resumo

## ✅ Alterações Implementadas

### Backend (Java Spring Boot)

#### 1. **AuthController.java**
- ✅ Adicionado imports para ResponseCookie e HttpHeaders
- ✅ Modificado endpoint `/auth/login` para definir cookie HttpOnly
- ✅ Criado endpoint `/auth/logout` para limpar cookie
- ✅ Token JWT agora vai em cookie `jwt_token` com:
  - `httpOnly: true` (não acessível por JavaScript)
  - `secure: false` (TODO: mudar para true em produção com HTTPS)
  - `sameSite: Lax` (proteção CSRF)
  - `maxAge: 3600` (1 hora)
  - `path: /`

#### 2. **JwtAuthenticationFilter.java**
- ✅ Adicionado suporte para ler token de cookie
- ✅ Prioridade: Cookie JWT → fallback para Authorization header (compatibilidade)
- ✅ Extração de UUID funciona com ambos os métodos

### Frontend (JavaScript)

#### 3. **auth-utils.js** (NOVO)
- ✅ Biblioteca utilitária para autenticação com cookies
- ✅ Métodos principais:
  - `AuthUtils.login(username, password)` - Login com cookie automático
  - `AuthUtils.logout()` - Limpa cookie JWT
  - `AuthUtils.fetch(url, options)` - Fetch com `credentials: 'include'`
  - `AuthUtils.isAuthenticated()` - Verifica expiry em localStorage
  - `AuthUtils.requireAuth()` - Redireciona se não autenticado
  - `AuthUtils.redirectIfAuthenticated()` - Redireciona se já autenticado

#### 4. **login.html**
- ✅ Adicionado `<script src="/js/auth-utils.js"></script>`
- ✅ Modificado para usar `AuthUtils.login()` em vez de fetch manual
- ✅ Removido armazenamento de `jwt_token` em localStorage
- ✅ Mantido apenas dados não-sensíveis (username, token_expiry)

#### 5. **chat.html**
- ✅ Adicionado `<script src="/js/auth-utils.js"></script>`
- ✅ Modificado `window.onload` para usar `AuthUtils.requireAuth()`
- ✅ Modificado `checkAdminAccess()` para usar `AuthUtils.fetch()`

#### 6. **migration-check.js** (NOVO)
- ✅ Script que detecta tokens antigos em localStorage
- ✅ Avisa utilizador para fazer logout/login
- ✅ Previne novos armazenamentos de JWT em localStorage

---

## 🔄 Alterações Pendentes (Necessárias)

### Arquivos HTML que precisam ser atualizados:

1. **dashboard.html**
   - Adicionar `<script src="/js/auth-utils.js"></script>`
   - Substituir verificações de `localStorage.getItem('jwt_token')`
   - Usar `AuthUtils.requireAuth()` no `window.onload`
   - Atualizar todas as chamadas `fetch` para usar `AuthUtils.fetch()`

2. **admin-dashboard.html**
   - Adicionar `<script src="/js/auth-utils.js"></script>`
   - Substituir `localStorage.getItem('jwt_token')` por `AuthUtils`
   - Atualizar todos os `fetch` com `credentials: 'include'`

3. **usage.html**
   - Adicionar `<script src="/js/auth-utils.js"></script>`
   - Migrar para `AuthUtils.fetch()`

4. **upload.html**
   - Adicionar `<script src="/js/auth-utils.js"></script>`
   - Migrar para `AuthUtils.fetch()`

5. **index.html**
   - Adicionar `<script src="/js/auth-utils.js"></script>`
   - Usar `AuthUtils.redirectIfAuthenticated()`

6. **chat.html** (completar migração)
   - Substituir TODAS as ocorrências de:
     ```javascript
     const token = localStorage.getItem('jwt_token');
     fetch(url, {
         headers: { 'Authorization': `Bearer ${token}` }
     })
     ```
   - Por:
     ```javascript
     AuthUtils.fetch(url, { method: 'GET' })
     ```

### Funções específicas que precisam de mudanças no chat.html:

- `loadConversations()` - linha ~900
- `sendMessage()` - linha ~960
- `deleteConversation()` - linha ~1050
- `handleLogout()` - linha ~1210
- `loadUsageWidget()` - linha ~1220

---

## 📋 Checklist de Migração

### Backend
- [x] AuthController com cookies HttpOnly
- [x] JwtAuthenticationFilter lendo de cookie
- [x] Endpoint /auth/logout criado

### Frontend - Bibliotecas
- [x] auth-utils.js criado
- [x] migration-check.js criado

### Frontend - Páginas
- [x] login.html
- [ ] index.html
- [ ] dashboard.html
- [ ] chat.html (parcial - 30% completo)
- [ ] upload.html
- [ ] usage.html
- [ ] admin-dashboard.html

### Configuração
- [ ] Testar login com cookies
- [ ] Verificar cookie no DevTools (Application → Cookies)
- [ ] Testar logout
- [ ] Verificar que token NÃO aparece em localStorage
- [ ] TODO: Alterar `secure: true` em produção (HTTPS)

---

## 🔒 Benefícios de Segurança

### Antes (localStorage):
❌ Vulnerável a XSS - qualquer script malicioso pode ler o token
❌ Token acessível via `localStorage.getItem('jwt_token')`
❌ Pode ser roubado por extensões maliciosas
❌ Persiste mesmo após fechar o navegador (até expirar)

### Depois (HttpOnly Cookie):
✅ **Imune a XSS** - JavaScript NÃO pode acessar o cookie
✅ Cookie só é enviado automaticamente pelo navegador
✅ `httpOnly` flag previne leitura por scripts
✅ `sameSite: Lax` previne CSRF attacks
✅ Melhor controle de expiração

---

## 🚀 Próximos Passos

1. **Recompilar e reiniciar backend**:
   ```bash
   cd backend
   .\mvnw.cmd clean compile
   .\mvnw.cmd spring-boot:run
   ```

2. **Testar login**:
   - Abrir navegador em http://localhost:8080/login.html
   - Fazer login
   - Verificar DevTools → Application → Cookies
   - Deve aparecer `jwt_token` com flag HttpOnly ✓

3. **Completar migração dos HTMLs restantes**:
   - Usar padrão do login.html e chat.html como referência
   - Substituir todas as chamadas fetch manuais por `AuthUtils.fetch()`

4. **Em produção**:
   - Alterar `secure: false` → `secure: true` no AuthController
   - Configurar HTTPS no Tomcat ou usar proxy reverso (Nginx)
   - Configurar domínio correto no `sameSite`

---

## 📝 Notas Técnicas

### Como funciona agora:

1. **Login**: POST /auth/login → Server retorna `Set-Cookie: jwt_token=xxx; HttpOnly`
2. **Requests autenticados**: Browser envia cookie automaticamente com `credentials: 'include'`
3. **Backend**: JwtAuthenticationFilter lê cookie e valida
4. **Logout**: POST /auth/logout → Server retorna `Set-Cookie: jwt_token=; MaxAge=0`

### Compatibilidade retroativa:

O sistema ainda suporta Authorization header como fallback, permitindo:
- APIs externas continuarem funcionando
- Migração gradual do frontend
- Testes com ferramentas como Postman

### Atenção:

- **CORS**: O backend já tem `@CrossOrigin` configurado
- **Credentials**: Sempre usar `credentials: 'include'` em fetch
- **HTTPS**: Cookies seguras só funcionam 100% com HTTPS em produção
