# 📊 Como Executar o Script SQL de Token Tracking

## ⚡ Método Rápido (Recomendado)

### PostgreSQL:
```bash
psql -U postgres -d conkordnexus -f backend/token_tracking_schema.sql
```

### MySQL:
```bash
mysql -u root -p conkordnexus < backend/token_tracking_schema.sql
```

---

## 🖥️ Via Ferramentas Gráficas

### DBeaver / pgAdmin / MySQL Workbench:
1. Conecta à base de dados `conkordnexus`
2. Abre SQL Editor
3. Copia e cola o conteúdo de `token_tracking_schema.sql`
4. Executa (Ctrl+Enter ou botão Execute)

---

## 🔧 Testar se funcionou

Execute este SQL para verificar:

```sql
-- Verificar se tabela foi criada
SELECT table_name FROM information_schema.tables 
WHERE table_name = 'token_usage';

-- Verificar estrutura
\d token_usage  -- PostgreSQL
DESC token_usage;  -- MySQL

-- Testar insert
INSERT INTO token_usage (user_uuid, endpoint, prompt_tokens, completion_tokens, model)
VALUES ('test-uuid', 'chat', 100, 50, 'gpt-4-turbo');

-- Verificar
SELECT * FROM token_usage LIMIT 1;
```

---

## 🚨 Se der Erro

### Erro: "relation users does not exist"
**Causa**: Foreign key para tabela users
**Solução**: Comenta temporariamente as constraints:

```sql
-- Comente estas linhas no SQL:
-- CONSTRAINT fk_user FOREIGN KEY (user_uuid) REFERENCES users(uuid) ON DELETE CASCADE,
-- CONSTRAINT fk_conversation FOREIGN KEY (conversation_id) REFERENCES conversations(id) ON DELETE SET NULL
```

### Erro: "permission denied"
**Causa**: User sem permissões
**Solução**: Use superuser ou dê permissões:

```sql
GRANT ALL PRIVILEGES ON DATABASE conkordnexus TO seu_user;
```

---

## ✅ Próximos Passos

Após executar o SQL:
1. ✅ Reinicia o backend Java (ele vai detectar a nova tabela)
2. ✅ Continua com a implementação do token counting no código
3. ✅ Testa fazendo uma pergunta no chat

---

## 🆘 Precisa de Ajuda?

Se não conseguires executar, diz-me:
- Qual base de dados usas? (PostgreSQL/MySQL)
- Que ferramenta usas? (psql/DBeaver/outro)
- Qual erro aparece?
