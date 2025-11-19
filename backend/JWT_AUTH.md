# Autenticação JWT - Conkord Nexus Backend

## Visão Geral

O backend do Conkord Nexus implementa autenticação baseada em JWT (JSON Web Token) para proteger os endpoints da API.

## Configuração

### Variáveis de Ambiente

Adicione as seguintes variáveis ao arquivo `.env` ou configure no `application.properties`:

```properties
# JWT Secret Key (mínimo 256 bits)
JWT_SECRET=conkord-nexus-secret-key-change-in-production-min-256-bits

# JWT Expiration (em milissegundos, padrão: 1 hora)
JWT_EXPIRATION=3600000
```

### Utilizadores Padrão

Para testes, existem dois users em memória:

| Username | Password  |
|----------|-----------|
| admin    | admin123  |
| user     | user123   |

⚠️ **IMPORTANTE**: Em produção, substitua por uma tabela de users no PostgreSQL.

## Endpoints de Autenticação

### 1. Login

**Endpoint**: `POST /auth/login`

**Request Body**:
```json
{
  "username": "admin",
  "password": "admin123"
}
```

**Response** (200 OK):
```json
{
  "token": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "type": "Bearer",
  "username": "admin",
  "expiresIn": 3600
}
```

**Erros**:
- `401 Unauthorized`: Credenciais inválidas
- `400 Bad Request`: Dados de entrada inválidos

### 2. Validar Token

**Endpoint**: `GET /auth/validate`

**Headers**:
```
Authorization: Bearer <seu-token-jwt>
```

**Response** (200 OK):
```json
"Token válido"
```

**Erros**:
- `401 Unauthorized`: Token inválido ou expirado

## Utilizando Autenticação

### 1. Obter Token

Primeiro, faça login para obter o token JWT:

```bash
curl -X POST http://localhost:8080/auth/login \
  -H "Content-Type: application/json" \
  -d '{
    "username": "admin",
    "password": "admin123"
  }'
```

### 2. Usar Token nas Requisições

Inclua o token no header `Authorization` de todas as requisições protegidas:

```bash
curl -X POST http://localhost:8080/assistant/query \
  -H "Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..." \
  -H "Content-Type: application/json" \
  -d '{
    "conversationId": null,
    "message": "Qual é o horário de funcionamento?"
  }'
```

### 3. JavaScript/Frontend

```javascript
// 1. Login
const loginResponse = await fetch('http://localhost:8080/auth/login', {
  method: 'POST',
  headers: {
    'Content-Type': 'application/json',
  },
  body: JSON.stringify({
    username: 'admin',
    password: 'admin123'
  })
});

const { token } = await loginResponse.json();

// 2. Guardar token (localStorage, sessionStorage, ou cookie)
localStorage.setItem('jwt_token', token);

// 3. Usar token em requisições
const response = await fetch('http://localhost:8080/assistant/query', {
  method: 'POST',
  headers: {
    'Content-Type': 'application/json',
    'Authorization': `Bearer ${token}`
  },
  body: JSON.stringify({
    conversationId: null,
    message: 'Minha pergunta'
  })
});
```

## Endpoints Públicos

Os seguintes endpoints **não requerem** autenticação:

- `POST /auth/login` - Login
- `GET /auth/validate` - Validar token
- `GET /health` - Health check
- `GET /chat.html` - Interface de chat
- `GET /error` - Página de erro

## Endpoints Protegidos

Todos os outros endpoints requerem autenticação JWT:

- `POST /assistant/query` - Enviar query ao assistente
- Qualquer outro endpoint futuro

## Segurança em Produção

### ⚠️ Checklist de Segurança

1. **Alterar JWT Secret**:
   - Gerar uma chave secreta forte (mínimo 256 bits)
   - Nunca compartilhar ou versionar a chave

2. **Usar HTTPS**:
   - Configurar TLS/SSL no servidor
   - Tokens nunca devem ser transmitidos em HTTP

3. **Implementar Tabela de Users**:
  - Substituir users em memória por tabela PostgreSQL
    - Implementar hash de senhas com BCrypt

4. **Configurar CORS**:
   - Especificar origens permitidas
   - Remover `*` da configuração CORS

5. **Implementar Rate Limiting**:
   - Limitar tentativas de login
   - Proteger contra ataques de força bruta

6. **Adicionar Refresh Tokens**:
   - Implementar tokens de renovação
   - Reduzir tempo de expiração dos tokens de acesso

7. **Logs e Monitoramento**:
   - Registrar tentativas de autenticação
   - Monitorar tokens inválidos

## Troubleshooting

### Erro: "Token inválido"

- Verifique se o token não expirou (padrão: 1 hora)
- Certifique-se de incluir o prefixo "Bearer " no header
- Verifique se a `JWT_SECRET` está correta

### Erro: "Credenciais inválidas"

- Verifique username e password
- Certifique-se de usar os users padrão: admin/admin123 ou user/user123

### Erro: "403 Forbidden"

- Certifique-se de que está enviando o token JWT
- Verifique se o endpoint requer autenticação

## Próximos Passos

1. **Criar Tabela de users**:
   ```sql
   CREATE TABLE users (
       id SERIAL PRIMARY KEY,
       username VARCHAR(50) UNIQUE NOT NULL,
       password VARCHAR(255) NOT NULL,
       email VARCHAR(100),
       enabled BOOLEAN DEFAULT true,
       created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
   );
   ```

2. **Implementar Roles/Permissões**:
   - Adicionar tabela de roles
   - Implementar controle de acesso baseado em roles

3. **Adicionar Refresh Tokens**:
   - Criar endpoint de renovação
   - Implementar blacklist de tokens

## Referências

- [JWT.io](https://jwt.io/) - Documentação e debugger JWT
- [Spring Security](https://spring.io/projects/spring-security) - Documentação oficial
- [JJWT](https://github.com/jwtk/jjwt) - Biblioteca JWT para Java
