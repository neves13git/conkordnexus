import os
import logging
from pathlib import Path
from fastapi import FastAPI, HTTPException, UploadFile, File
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


class MiddlewareRequest(BaseModel):
    chat_id: int | None = Field(
        default=None,
        description="Identificador do chat (gerado pelo backend na primeira interação)",
    )
    message: str = Field(..., min_length=1, max_length=4096, description="Pergunta do utilizador")


class MiddlewareResponse(BaseModel):
    chat_id: int
    ai_message: str
    reasoning: str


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

    Recebe a mensagem do utilizador, processa através do workflow LangGraph,
    e retorna resposta gerada pela LLM com reasoning.
    """
    if not payload.message.strip():
        raise HTTPException(status_code=400, detail="message não pode estar vazio")

    if _workflow is None:
        raise HTTPException(
            status_code=503,
            detail="Serviço de IA não disponível. Verifique a configuração da OPENAI_API_KEY."
        )

    chat_id = payload.chat_id or 0

    try:
        logger.info(f"Processando query - chatId: {chat_id}, message length: {len(payload.message)}")

        # Executar workflow LangGraph
        initial_state = {
            "messages": [],
            "user_query": payload.message,
            "reasoning": "",
            "retrieved_context": ""
        }

        result = _workflow.invoke(initial_state)

        # Extrair resposta e reasoning
        ai_message = result["messages"][-1].content if result.get("messages") else "Erro ao processar resposta"
        reasoning = result.get("reasoning", "Reasoning não disponível")

        logger.info(f"Query processada com sucesso - chatId: {chat_id}")

        return MiddlewareResponse(
            chat_id=chat_id,
            ai_message=ai_message,
            reasoning=reasoning
        )

    except Exception as e:
        logger.error(f"Erro ao processar query - chatId: {chat_id}: {e}", exc_info=True)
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
    """Serve a interface web de upload de documentos."""
    upload_html = Path(__file__).parent / "upload.html"
    if upload_html.exists():
        return HTMLResponse(content=upload_html.read_text(encoding='utf-8'))
    else:
        raise HTTPException(status_code=404, detail="Upload interface not found")


@app.post("/upload-pdf", summary="Upload PDF para Qdrant")
async def upload_pdf(file: UploadFile = File(...)):
    """
    Upload de um PDF que será processado e adicionado ao Qdrant.
    
    - Aceita apenas arquivos PDF
    - Divide em chunks
    - Cria embeddings
    - Adiciona à coleção existente
    """
    # Verificar tipo de arquivo
    if not file.filename.endswith('.pdf'):
        raise HTTPException(status_code=400, detail="Apenas arquivos PDF são aceites")
    
    if _vectorstore is None:
        raise HTTPException(
            status_code=503,
            detail="Vectorstore não disponível. Verifique configuração do Qdrant."
        )
    
    try:
        # Salvar arquivo temporariamente
        temp_dir = Path(__file__).parent / "temp"
        temp_dir.mkdir(exist_ok=True)
        temp_path = temp_dir / file.filename
        
        logger.info(f"Recebendo upload: {file.filename}")
        
        # Salvar arquivo
        content = await file.read()
        with open(temp_path, "wb") as f:
            f.write(content)
        
        # Processar PDF
        loader = PyPDFLoader(str(temp_path))
        docs = loader.load()
        logger.info(f"PDF carregado: {len(docs)} páginas")
        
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
        
        # Adicionar ao Qdrant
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
        logger.error(f"Erro ao processar PDF {file.filename}: {e}", exc_info=True)
        # Limpar arquivo temporário em caso de erro
        if temp_path.exists():
            temp_path.unlink()
        raise HTTPException(
            status_code=500,
            detail=f"Erro ao processar PDF: {str(e)}"
        )


@app.get("/documents", summary="Listar documentos no Qdrant")
async def list_documents():
    """Lista todos os documentos únicos armazenados no Qdrant."""
    if _vectorstore is None:
        raise HTTPException(
            status_code=503,
            detail="Vectorstore não disponível."
        )
    
    try:
        client = QdrantClient(host=_qdrant_host, port=_qdrant_port)
        
        # Prcocrurar alguns pontos para extrair metadados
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


