import os
import logging
import requests
from pathlib import Path
from typing import List
from fastapi import FastAPI, HTTPException, UploadFile, File, Header
from fastapi.responses import JSONResponse, HTMLResponse, RedirectResponse
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field
from dotenv import load_dotenv
from langchain_openai import OpenAIEmbeddings
from langchain_qdrant import QdrantVectorStore
from langchain_community.document_loaders import PyPDFLoader
from langchain_text_splitters import RecursiveCharacterTextSplitter
from qdrant_client import QdrantClient

from agent import create_agent_workflow, create_llm_instance

# Carregar variáveis de ambiente
load_dotenv()

# Configurar logging
logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s - %(name)s - %(levelname)s - %(message)s"
)
logger = logging.getLogger(__name__)

# Backend URL para validação de permissões
BACKEND_URL = os.getenv("BACKEND_URL", "http://localhost:8080")


class MiddlewareRequest(BaseModel):
    message: str = Field(..., min_length=1, max_length=4096, description="Pergunta do utilizador")
    history: List[dict[str, str]] = Field(
        default_factory=list,
        description="Histórico de mensagens anteriores da conversa"
    )


class MiddlewareResponse(BaseModel):
    ai_message: str
    reasoning: str
    prompt_tokens: int = 0
    completion_tokens: int = 0
    total_tokens: int = 0
    model: str = "unknown"


app = FastAPI(
    title="Conkord Nexus Middleware",
    description="Serviço intermediário responsável por orquestrar chamadas ao LangGraph/LLM.",
    version="0.2.0",
)

# Configurar CORS para permitir uploads do HTML local
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Inicialização LLM, Qdrant e workflow
_openai_api_key = os.getenv("OPENAI_API_KEY")
_openai_model = os.getenv("OPENAI_MODEL", "gpt-4.1-nano")
_openai_temperature = float(os.getenv("OPENAI_TEMPERATURE", "0.0"))
_qdrant_host = os.getenv("QDRANT_HOST", "localhost")
_qdrant_port = int(os.getenv("QDRANT_PORT", "6333"))
_qdrant_collection = os.getenv("QDRANT_COLLECTION_NAME", "conkord_knowledge")

if not _openai_api_key:
    logger.warning("OPENAI_API_KEY não configurada. O serviço não funciona corretamente.")

_llm = None
_vectorstore = None
_workflow = None

if _openai_api_key:
    try:
        # Inicializar LLM
        _llm = create_llm_instance(_openai_api_key, _openai_model, _openai_temperature)
        logger.info(f"LLM inicializado com modelo: {_openai_model}")
        
        # Tentar conectar ao Qdrant
        try:
            qdrant_client = QdrantClient(host=_qdrant_host, port=_qdrant_port)
            
            # Verificar se a coleção existe
            collections = qdrant_client.get_collections().collections
            collection_names = [col.name for col in collections]
            
            if _qdrant_collection in collection_names:
                embeddings = OpenAIEmbeddings(
                    openai_api_key=_openai_api_key,
                    model="text-embedding-3-small"
                )
                
                _vectorstore = QdrantVectorStore(
                    client=qdrant_client,
                    collection_name=_qdrant_collection,
                    embedding=embeddings
                )
                logger.info(f"✓ Qdrant conectado - coleção '{_qdrant_collection}' disponível")
            else:
                logger.warning(f"Coleção '{_qdrant_collection}' não encontrada no Qdrant. UPload necessário.")
        except Exception as e:
            logger.warning(f"Não foi possível conectar ao Qdrant: {e}. RAG será desativado.")
        
        # Criar workflow
        _workflow = create_agent_workflow(_llm, _vectorstore)
        logger.info("LangGraph workflow inicializado" + (" com RAG" if _vectorstore else " sem RAG"))
    except Exception as e:
        logger.error(f"Erro ao inicializar LangGraph: {e}", exc_info=True)


@app.on_event("startup")
async def startup_event():
    """Evento executado na inicialização da aplicação."""
    if not _openai_api_key:
        logger.error("OPENAI_API_KEY não configurada. Configurar a variável de ambiente.")
    elif _workflow is None:
        logger.error("Workflow LangGraph não foi inicializado corretamente.")


@app.post("/respond", response_model=MiddlewareResponse)
async def generate_response(payload: MiddlewareRequest) -> MiddlewareResponse:
    """
    Endpoint que processa queries através do LangGraph e OpenAI.

    Recebe a mensagem do utilizador e histórico, processa através do workflow LangGraph,
    e retorna resposta gerada pela LLM com reasoning.
    """
    if not payload.message.strip():
        raise HTTPException(status_code=400, detail="message não pode estar vazio")

    if _workflow is None:
        raise HTTPException(
            status_code=503,
            detail="Serviço de IA não disponível. Verifique a configuração da OPENAI_API_KEY."
        )

    try:
        logger.info(f"📥 [INÍCIO] Processando query")
        logger.info(f"   → Mensagem: '{payload.message[:100]}...' (length: {len(payload.message)})")
        logger.info(f"   → Histórico: {len(payload.history)} mensagens")

        # Executar workflow LangGraph com histórico
        initial_state = {
            "messages": [],
            "user_query": payload.message,
            "reasoning": "",
            "retrieved_context": "",
            "history": payload.history,  # Passar histórico para o agent
            "prompt_tokens": 0,
            "completion_tokens": 0,
            "total_tokens": 0,
            "model_name": _openai_model
        }

        logger.info(f"🔄 Executando workflow LangGraph...")
        result = _workflow.invoke(initial_state)
        
        # Log do contexto recuperado
        retrieved_ctx = result.get("retrieved_context", "")
        if retrieved_ctx:
            logger.info(f"✓ Contexto recuperado: {len(retrieved_ctx)} caracteres")
        else:
            logger.warning(f"⚠️ Nenhum contexto recuperado do Qdrant")

        # Extrair resposta e reasoning
        ai_message = result["messages"][-1].content if result.get("messages") else "Erro ao processar resposta"
        reasoning = result.get("reasoning", "Reasoning não disponível")

        # Extrair tokens diretamente do result
        prompt_tokens = result.get("prompt_tokens", 0)
        completion_tokens = result.get("completion_tokens", 0)
        total_tokens = result.get("total_tokens", 0)
        model_name = result.get("model_name", _openai_model)

        logger.info(f"✅ [SUCESSO] Query processada")
        logger.info(f"   → Resposta: {len(ai_message)} caracteres")
        logger.info(f"   → Tokens: {total_tokens} (prompt: {prompt_tokens}, completion: {completion_tokens})")
        logger.info(f"   → Reasoning: {reasoning}")

        return MiddlewareResponse(
            ai_message=ai_message,
            reasoning=reasoning,
            prompt_tokens=prompt_tokens,
            completion_tokens=completion_tokens,
            total_tokens=total_tokens,
            model=model_name
        )

    except Exception as e:
        logger.error(f"❌ [ERRO] Ao processar query: {e}", exc_info=True)
        raise HTTPException(
            status_code=500,
            detail=f"Erro ao processar query: {str(e)}"
        )


@app.get("/health", summary="Health check")
async def health_check() -> dict[str, str]:
    return {"status": "ok"}


@app.get("/chat", summary="Redirecionar para Chat do Backend")
async def chat_interface():
    """Redireciona para a interface de chat do backend Java (com persistência)."""
    return RedirectResponse(url="http://localhost:8080/chat.html")


@app.get("/upload", response_class=HTMLResponse, summary="Interface de Upload")
async def upload_interface():
    """
    Serve a interface web de upload de documentos.
    A validação ADMIN é feita no JavaScript da página.
    """
    upload_html = Path(__file__).parent / "upload.html"
    if upload_html.exists():
        return HTMLResponse(content=upload_html.read_text(encoding='utf-8'))
    else:
        raise HTTPException(status_code=404, detail="Upload interface not found")


@app.post("/upload-pdf", summary="Upload PDF para Qdrant")
async def upload_pdf(
    file: UploadFile = File(...),
    authorization: str = Header(None)
):
    """
    Upload de um PDF que será processado e adicionado ao Qdrant.
    REQUER: Role ADMIN
    
    - Aceita apenas arquivos PDF
    - Divide em chunks
    - Cria embeddings
    - Adiciona à coleção existente
    """
    # Verificar autenticação e role ADMIN
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(
            status_code=401,
            detail="Token de autenticação não fornecido. Acesso negado."
        )
    
    token = authorization.replace("Bearer ", "")
    
    # Validar com backend se user é ADMIN
    try:
        import requests
        backend_url = os.getenv("BACKEND_URL", "http://localhost:8080")
        response = requests.get(
            f"{backend_url}/admin/check",
            headers={"Authorization": f"Bearer {token}"},
            timeout=5
        )
        
        if response.status_code != 200:
            raise HTTPException(
                status_code=403,
                detail="Acesso negado. Apenas administradores podem fazer upload de documentos."
            )
        
        admin_data = response.json()
        logger.info(f"Upload autorizado para admin: {admin_data.get('username')}")
        
    except requests.exceptions.RequestException as e:
        logger.error(f"Erro ao validar permissões com backend: {e}")
        raise HTTPException(
            status_code=503,
            detail="Erro ao validar permissões. Tente novamente."
        )
    
    # Verificar tipo de arquivo
    if not file.filename.endswith('.pdf'):
        raise HTTPException(status_code=400, detail="Apenas arquivos PDF são aceites")
    
    try:
        # Conectar ao Qdrant
        qdrant_client = QdrantClient(host=_qdrant_host, port=_qdrant_port)
        
        # Verificar se a coleção existe
        collections = [col.name for col in qdrant_client.get_collections().collections]
        collection_exists = _qdrant_collection in collections
        
        # Salvar arquivo temporariamente
        temp_dir = Path(__file__).parent / "temp"
        temp_dir.mkdir(exist_ok=True)
        temp_path = temp_dir / file.filename
        
        logger.info(f"Recebendo upload: {file.filename}")
        
        # Salvar arquivo
        content = await file.read()
        with open(temp_path, "wb") as f:
            f.write(content)
        
        # Processar PDF com encoding UTF-8
        loader = PyPDFLoader(str(temp_path), extract_images=False)
        docs = loader.load()
        logger.info(f"PDF carregado: {len(docs)} páginas")
        
        # Garantir encoding UTF-8 correto no conteúdo
        for doc in docs:
            if doc.page_content:
                try:
                    # Se tiver bytes, decodificar como UTF-8
                    if isinstance(doc.page_content, bytes):
                        doc.page_content = doc.page_content.decode('utf-8', errors='ignore')
                    # Normalizar texto para UTF-8
                    doc.page_content = doc.page_content.encode('utf-8', errors='ignore').decode('utf-8')
                except:
                    pass
        
        # Dividir em chunks
        splitter = RecursiveCharacterTextSplitter(
            chunk_size=int(os.getenv("CHUNK_SIZE", "1000")),
            chunk_overlap=int(os.getenv("CHUNK_OVERLAP", "200"))
        )
        chunks = splitter.split_documents(docs)
        
        # Adicionar metadata
        for chunk in chunks:
            chunk.metadata["source_file"] = file.filename
        
        logger.info(f"Criados {len(chunks)} chunks")
        
        # Criar embeddings
        embeddings = OpenAIEmbeddings(
            openai_api_key=_openai_api_key,
            model="text-embedding-3-small"
        )
        
        # Adicionar ao Qdrant (criar coleção se não existir)
        if not collection_exists:
            logger.info(f"Criando nova coleção '{_qdrant_collection}'...")
            vectorstore = QdrantVectorStore.from_documents(
                chunks,
                embeddings,
                url=f"http://{_qdrant_host}:{_qdrant_port}",
                collection_name=_qdrant_collection,
            )
            
            # Atualizar variável global
            global _vectorstore
            _vectorstore = vectorstore
            
            # Recriar workflow com o novo vectorstore
            global _workflow
            _workflow = create_agent_workflow(_llm, _vectorstore)
            
            logger.info(f"✓ Coleção '{_qdrant_collection}' criada e workflow atualizado")
        else:
            # Adicionar à coleção existente
            if _vectorstore is None:
                # Reinicializar vectorstore se necessário
                _vectorstore = QdrantVectorStore(
                    client=qdrant_client,
                    collection_name=_qdrant_collection,
                    embedding=embeddings
                )
                _workflow = create_agent_workflow(_llm, _vectorstore)
                
            _vectorstore.add_documents(chunks)
        
        # Limpar arquivo temporário
        temp_path.unlink()
        
        logger.info(f"✓ Upload concluído: {file.filename}")
        
        return JSONResponse(
            status_code=200,
            content={
                "message": "PDF carregado com sucesso",
                "filename": file.filename,
                "pages": len(docs),
                "chunks": len(chunks),
                "collection": _qdrant_collection
            }
        )
    
    except Exception as e:
        logger.error(f"Erro ao processar PDF {file.filename if file else 'unknown'}: {e}", exc_info=True)
        # Limpar arquivo temporário em caso de erro
        try:
            if 'temp_path' in locals() and temp_path.exists():
                temp_path.unlink()
        except:
            pass
        raise HTTPException(
            status_code=500,
            detail=f"Erro ao processar PDF: {str(e)}"
        )


@app.get("/documents", summary="Listar documentos no Qdrant")
async def list_documents():
    """Lista todos os documentos únicos armazenados no Qdrant."""
    try:
        client = QdrantClient(host=_qdrant_host, port=_qdrant_port)
        
        # Verificar se a coleção existe
        collections = [col.name for col in client.get_collections().collections]
        
        if _qdrant_collection not in collections:
            # Coleção não existe ainda
            return {
                "collection": _qdrant_collection,
                "total_documents": 0,
                "documents": []
            }
        
        # Procurar alguns pontos para extrair metadados
        result = client.scroll(
            collection_name=_qdrant_collection,
            limit=100,
            with_payload=True
        )
        
        # Extrair nomes únicos de arquivos
        files = set()
        for point in result[0]:
            if point.payload and "metadata" in point.payload:
                source = point.payload["metadata"].get("source_file")
                if source:
                    files.add(source)
        
        return {
            "collection": _qdrant_collection,
            "total_documents": len(files),
            "documents": sorted(list(files))
        }
    
    except Exception as e:
        logger.error(f"Erro ao listar documentos: {e}", exc_info=True)
        raise HTTPException(
            status_code=500,
            detail=f"Erro ao listar documentos: {str(e)}"
        )


