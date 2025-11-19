# Conkord Nexus - Smart Knowledge Assistant 🤖

Sistema de assistente conversacional inteligente que utiliza IA (OpenAI) com RAG (Retrieval-Augmented Generation) para responder perguntas baseadas em documentação interna da empresa.

## 🏗️ Arquitetura

```
┌─────────────┐      ┌──────────────────┐      ┌────────────────────┐
│   Cliente   │─────▶│  Backend Java    │─────▶│  Middleware Python │
│  (Frontend) │      │  (Spring Boot)   │      │   (FastAPI+RAG)    │
└─────────────┘      └──────────────────┘      └────────────────────┘
                              │                           │
                              ▼                           ▼
                      ┌──────────────┐          ┌─────────────────┐
                      │  PostgreSQL  │          │ Qdrant + OpenAI │
                      │  (Histórico) │          │   (Vectorstore) │
                      └──────────────┘          └─────────────────┘
```

### Componentes

1. **Backend (Java Spring Boot)** - Porta 8080
   - Gestão de interações (persistência)
   - Comunicação com middleware Python
   - API REST para clientes

2. **Middleware (Python FastAPI)** - Porta 8000
   - Workflow LangGraph com RAG
   - Retrieval de documentos relevantes (Qdrant)
   - Geração de respostas contextualizadas (OpenAI)

3. **PostgreSQL** (Docker) - Porta 5432
   - Base de dados para histórico de conversas

4. **Qdrant** (Docker) - Porta 6333
   - Vectorstore para documentação interna
   - Busca semântica de contexto relevante

## 🚀 Setup Rápido

### 1. Pré-requisitos

- **Docker** & Docker Compose
- **Java 17+** e Maven
- **Python 3.12+**
- **OpenAI API Key**

### 2. Iniciar Infraestrutura (PostgreSQL + Qdrant)

```bash
docker-compose up -d
```

Verificar:
- PostgreSQL: `docker ps` (porta 5432)
- Qdrant Dashboard: http://localhost:6333/dashboard

### 3. Configurar Middleware Python

```bash
cd middleware

# Criar .env
cp .env.example .env

# Editar .env e adicionar OPENAI_API_KEY

# Instalar dependências
pip install -r requirements.txt

# Iniciar middleware
uvicorn app:app --host 0.0.0.0 --port 8000 --reload

# Upload documentos via localhost:8000/Upload
```

### 4. Iniciar Backend Java

```bash
cd backend

# Compilar e executar
./mvnw spring-boot:run
# Ou no Windows:
mvnw.cmd spring-boot:run
```

Backend estará disponível em: http://localhost:8080

## 📡 Endpoints

### Backend (Java)

**POST** `/assistant/query`
```json
{
  "conversationId": null,  // null para nova conversa
  "message": "Como configurar o produto X?"
}
```

**Response:**
```json
{
  "conversationId": 1,
  "userMessage": "Como configurar o produto X?",
  "aiMessage": "Para configurar o produto X, siga os seguintes passos...",
  "createdAt": "2025-11-12T10:30:00Z"
}
```

### Middleware (Python)

**POST** `/respond`
```json
{
  "message": "Como configurar o produto X?",
  "history": [
    {"role": "user", "content": "Olá"},
    {"role": "assistant", "content": "Olá! Como posso ajudar?"}
  ]
}
```

**GET** `/health` - Health check

## 🔄 Fluxo de Processamento

1. **Cliente** envia pergunta para Backend Java
2. **Backend** persiste na base de dados
3. **Backend** chama Middleware Python
4. **Middleware** busca contexto relevante no **Qdrant** (top 3 documentos)
5. **Middleware** envia contexto + pergunta para **OpenAI LLM**
6. **LLM** gera resposta contextualizada
7. **Backend** atualiza base de dados
8. **Backend** retorna resposta ao cliente

## 📚 Carregar Documentação

Para adicionar documentação interna ao sistema:

1. Coloque PDFs em `middleware/documents/`
2. Execute: `python middleware/load_documents.py`
3. Os documentos serão processados e indexados no Qdrant

## 🛠️ Configurações

### Middleware (.env)
```env
OPENAI_API_KEY=sk-...
OPENAI_MODEL=gpt-4.1-nano
QDRANT_HOST=localhost
QDRANT_PORT=6333
QDRANT_COLLECTION_NAME=conkord_knowledge
```

### Backend (application.properties)
```properties
spring.datasource.url=jdbc:postgresql://localhost:5432/conkord_nexus
middleware.base-url=http://localhost:8000
```

## 📝 Estrutura do Projeto

```
ConkordNexus/
├── backend/                 # Spring Boot application
│   ├── src/main/java/...   # Controllers, Services, Models
│   ├── pom.xml
│   └── application.properties
├── middleware/              # Python FastAPI service
│   ├── app.py              # API endpoints
│   ├── agent.py            # LangGraph workflow with RAG
│   ├── load_documents.py   # PDF loader script
│   ├── documents/          # PDF files (add here)
│   └── requirements.txt
├── docker-compose.yml      # PostgreSQL + Qdrant
└── README.md
```

## 🧪 Testar o Sistema

### 1. Via cURL

```bash
# Backend
curl -X POST http://localhost:8080/assistant/query \
  -H "Content-Type: application/json" \
  -d '{"message": "Como faço X?"}'

# Middleware
curl -X POST http://localhost:8000/respond \
  -H "Content-Type: application/json" \
  -d '{"message": "Como faço X?"}'
```

### 2. Via Postman

Importe a coleção disponível em: (criar se necessário)

## 🐛 Troubleshooting

### Qdrant não conecta
```bash
docker ps  # Verificar se está a correr
docker logs conkord-qdrant  # Ver logs
```

### PostgreSQL não conecta
```bash
docker ps  # Verificar
docker logs conkord-postgres
```

### Middleware sem RAG
- Verifique se executou `load_documents.py`
- Verifique se há PDFs em `middleware/documents/`
- Sistema funciona sem RAG mas com respostas genéricas

## 📊 Monitorização

- **Qdrant Dashboard**: http://localhost:6333/dashboard
- **Backend Logs**: Console do Spring Boot
- **Middleware Logs**: Console do Uvicorn

## 🔐 Segurança

- Nunca commite `.env` com chaves reais
- Use variáveis de ambiente em produção
- Configure autenticação apropriada para produção

## 📄 Licença

[Especificar licença]

---

**Desenvolvido por Conkord Nexus Team** 🚀
