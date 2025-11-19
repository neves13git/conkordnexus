# Sistema de Controlo de Acesso por Roles

## Overview

O ConkordNexus implementa controlo de acesso baseado em **roles** (funções) para proteger funcionalidades sensíveis como o upload de documentos.

## Roles Disponíveis

### 1. **USER** (Padrão)
- Role atribuída automaticamente a novos utilizadores
- Permissões:
  - ✅ Fazer login
  - ✅ Criar e gerir conversas
  - ✅ Enviar mensagens ao assistente
  - ✅ Ver histórico de conversas
  - ❌ **Não pode fazer upload de documentos**

### 2. **ADMIN** (Administrador)
- Role com permissões elevadas
- Permissões:
  - ✅ Todas as permissões de USER
  - ✅ **Upload de documentos PDF**
  - ✅ Acesso a endpoints administrativos
  - ✅ Gestão do knowledge base (vectorstore)

## Como Criar um Utilizador ADMIN

### Opção 1: Via SQL (Direto na Base de Dados)

```sql
-- Criar novo utilizador ADMIN
INSERT INTO users (uuid, username, password, email, role, created_at)
VALUES (
    UUID(),  -- ou gerar UUID manualmente
    'admin',
    '$2a$10$...',  -- Password encriptada com BCrypt
    'admin@conkord.com',
    'ADMIN',
    NOW()
);

-- Atualizar utilizador existente para ADMIN
UPDATE users 
SET role = 'ADMIN' 
WHERE username = 'pedro';
```

### Opção 2: Via API (Depois de Criar)

1. Criar utilizador normal via `/auth/register`
2. Atualizar role manualmente na base de dados (usar SQL acima)

**Nota:** Não existe endpoint público para criar ADMIN por razões de segurança.

## Como Verificar se Utilizador é ADMIN

### Endpoint de Verificação

```http
GET /admin/check
Authorization: Bearer {JWT_TOKEN}
```

**Resposta (Sucesso - 200):**
```json
{
  "isAdmin": true,
  "username": "admin",
  "role": "ADMIN"
}
```

**Resposta (Negado - 403):**
```json
{
  "detail": "Acesso negado"
}
```

## Upload de Documentos (Apenas ADMIN)

### Backend Endpoint
O endpoint `/upload-pdf` no middleware Python **requer autenticação ADMIN**.

### Como Funciona

1. **Frontend/Cliente** envia request com token JWT:
   ```http
   POST http://localhost:5001/upload-pdf
   Authorization: Bearer {JWT_TOKEN}
   Content-Type: multipart/form-data

   file: documento.pdf
   ```

2. **Middleware Python** valida o token:
   - Extrai token do header `Authorization`
   - Chama backend Java: `GET /admin/check`
   - Verifica se response é 200 (ADMIN confirmado)

3. **Se ADMIN confirmado**:
   - Processa o PDF
   - Divide em chunks
   - Cria embeddings
   - Adiciona ao Qdrant

4. **Se NÃO for ADMIN**:
   - Retorna erro 403 Forbidden
   - Mensagem: "Acesso negado. Apenas administradores podem fazer upload de documentos."

## Estrutura de Autenticação

### CustomUserDetails
```java
public class CustomUserDetails implements UserDetails {
    private final String uuid;
    private final String username;
    private final String password;
    private final String role;  // ← Role do utilizador
    
    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
```

### JWT Token
O token JWT contém:
- **Subject**: UUID do utilizador
- **Claims**: Username
- **Authorities**: Extraídas da BD quando o token é validado

## Exemplos de Uso

### 1. Login como ADMIN
```bash
curl -X POST http://localhost:8080/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "username": "admin",
    "password": "admin123"
  }'
```

**Resposta:**
```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "username": "admin",
  "expiresIn": 3600
}
```

### 2. Verificar Role
```bash
curl -X GET http://localhost:8080/admin/check \
  -H "Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..."
```

### 3. Upload de Documento (ADMIN)
```bash
curl -X POST http://localhost:5001/upload-pdf \
  -H "Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..." \
  -F "file=@documento.pdf"
```

### 4. Tentar Upload como USER (Falha)
```bash
curl -X POST http://localhost:5001/upload-pdf \
  -H "Authorization: Bearer {USER_TOKEN}" \
  -F "file=@documento.pdf"

# Retorna: 403 Forbidden
# "Acesso negado. Apenas administradores podem fazer upload de documentos."
```

## Configuração

### Backend (application.properties)
Nenhuma configuração adicional necessária.

### Middleware (.env)
```env
BACKEND_URL=http://localhost:8080
```

## Segurança

### Boas Práticas Implementadas

1. ✅ **Validação no Backend**: Middleware valida com backend antes de processar upload
2. ✅ **Token JWT**: Autenticação stateless
3. ✅ **Role no Token**: Authorities extraídas da BD em cada request
4. ✅ **@PreAuthorize**: Anotação Spring Security para proteger endpoints
5. ✅ **Timeout**: Requests de validação têm timeout de 5s

### Melhorias Futuras

- [ ] Endpoint para promover USER → ADMIN (apenas para SUPER_ADMIN)
- [ ] Audit log de ações administrativas
- [ ] Rate limiting em endpoints sensíveis
- [ ] Refresh tokens
- [ ] 2FA para contas ADMIN

## Troubleshooting

### "Acesso negado" ao fazer upload
- ✅ Verificar se utilizador tem role ADMIN na BD
- ✅ Token JWT ainda válido (não expirado)
- ✅ Backend está acessível pelo middleware

### "Erro ao validar permissões"
- ✅ Backend Java está a correr
- ✅ `BACKEND_URL` configurado corretamente no middleware
- ✅ Network entre middleware e backend funcional

### Verificar role na Base de Dados
```sql
SELECT uuid, username, role, created_at 
FROM users 
WHERE username = 'pedro';
```
