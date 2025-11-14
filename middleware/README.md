# Conkord Nexus Middleware (Python)

Serviço FastAPI que orquestra chamadas ao LangGraph/OpenAI com RAG (Retrieval-Augmented Generation) usando Qdrant vectorstore para gerar respostas inteligentes baseadas em documentação interna.

## Estrutura

```
middleware/
├── app.py              # API FastAPI com endpoints /respond e /health
├── agent.py            # Workflow LangGraph com RAG para processar queries
├── load_documents.py   # Script para carregar PDFs no Qdrant
├── requirements.txt    # Dependências (FastAPI, LangGraph, Qdrant, etc.)
├── documents/          # Pasta para colocar PDFs da documentação interna
├── .env                # Variáveis de ambiente (criar manualmente)
└── .env.example        # Exemplo de configuração
```

## Configuração

### 1. Criar ficheiro `.env`

Copie `.env.example` para `.env` e configure:

```env
# OpenAI Configuration
OPENAI_API_KEY=your_openai_api_key_here
OPENAI_MODEL=gpt-4.1-nano
OPENAI_TEMPERATURE=0.7

# Qdrant Configuration
QDRANT_HOST=localhost
QDRANT_PORT=6333
QDRANT_COLLECTION_NAME=conkord_knowledge

# Document Processing
CHUNK_SIZE=1000
CHUNK_OVERLAP=200
```

### 2. Iniciar Docker (PostgreSQL + Qdrant)

Na pasta raiz do projeto:

```bash
docker-compose up -d
```

Isto irá iniciar:
- **PostgreSQL** na porta 5432
- **Qdrant** na porta 6333

Aceder ao dashboard do Qdrant: http://localhost:6333/dashboard

### 3. Instalar dependências Python

```bash
cd middleware
pip install -r requirements.txt
```

### 4. Carregar documentação no Qdrant

1. **Adicione seus PDFs** na pasta `documents/`:
   ```
   middleware/documents/
   ├── company_procedures.pdf
   ├── product_configurations.pdf
   └── compliance_requirements.pdf
   ```

2. **Execute o script de carregamento**:
   ```bash
   python load_documents.py
   ```

   O script irá:
   - Ler todos os PDFs da pasta `documents/`
   - Dividir em chunks de 1000 caracteres
   - Criar embeddings usando OpenAI
   - Armazenar no Qdrant na coleção `conkord_knowledge`

### 5. Iniciar a API

```bash
uvicorn app:app --host 0.0.0.0 --port 8000 --reload
```

## Endpoints

### `POST /respond`
Processa query através do LangGraph com RAG (busca contexto no Qdrant + OpenAI).

**Request:**
```json
{
  "message": "Como configurar o produto X?",
  "chat_id": 1
}
```

**Response:**
```json
{
  "chat_id": 1,
  "ai_message": "Para configurar o produto X, siga os seguintes passos...",
  "reasoning": "Recuperados 3 documentos relevantes do Qdrant. Query processada através do LangGraph com RAG..."
}
```

### `GET /health`
Health check do serviço.

## Funcionalidades

- ✅ Integração com OpenAI via LangChain
- ✅ Workflow LangGraph para processamento de queries
- ✅ RAG (Retrieval-Augmented Generation) com Qdrant
- ✅ Processamento de PDFs com embeddings
- ✅ Logging estruturado
- ✅ Tratamento de erros
- ✅ Respostas contextualizadas baseadas em documentação interna

## Fluxo RAG

1. **Utilizador faz pergunta** → Backend envia para middleware
2. **Middleware busca contexto** → Qdrant retorna documentos relevantes (top 3)
3. **LLM recebe contexto + query** → OpenAI gera resposta contextualizada
4. **Resposta com fonte** → Middleware retorna resposta citando documentos

## Troubleshooting

### Qdrant não conecta
- Verifique se o Docker está a correr: `docker ps`
- Verifique se Qdrant está saudável: http://localhost:6333/health

### Coleção não encontrada
- Execute `python load_documents.py` para criar a coleção
- Verifique se há PDFs na pasta `documents/`

### Sem RAG (respostas genéricas)
- Verifique se o Qdrant está a correr
- Verifique logs do middleware na inicialização
- O sistema funciona sem RAG mas com respostas menos específicas

