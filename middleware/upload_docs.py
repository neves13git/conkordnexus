"""
Script simples para carregar documentos no Qdrant.
Uso: python upload_docs.py [pasta_com_pdfs]
"""

import os
import sys
from pathlib import Path
from dotenv import load_dotenv
from langchain_community.document_loaders import PyPDFLoader
from langchain_text_splitters import RecursiveCharacterTextSplitter
from langchain_openai import OpenAIEmbeddings
from langchain_qdrant import QdrantVectorStore
from qdrant_client import QdrantClient

# Garantir encoding UTF-8
if sys.platform.startswith('win'):
    import codecs
    if sys.stdout.encoding != 'utf-8':
        sys.stdout = codecs.getwriter('utf-8')(sys.stdout.buffer, 'strict')
    if sys.stderr.encoding != 'utf-8':
        sys.stderr = codecs.getwriter('utf-8')(sys.stderr.buffer, 'strict')

# Carregar .env
load_dotenv()

QDRANT_HOST = os.getenv("QDRANT_HOST", "localhost")
QDRANT_PORT = int(os.getenv("QDRANT_PORT", "6333"))
COLLECTION_NAME = os.getenv("QDRANT_COLLECTION_NAME", "conkord_knowledge")
OPENAI_API_KEY = os.getenv("OPENAI_API_KEY")


def upload_pdf(pdf_path: str):
    """Carrega um único PDF no Qdrant."""
    print(f"\n📄 A processar: {Path(pdf_path).name}")
    
    # 1. Carregar PDF com encoding UTF-8
    loader = PyPDFLoader(pdf_path, extract_images=False)
    docs = loader.load()
    print(f"   ✓ {len(docs)} páginas carregadas")
    
    # Garantir encoding UTF-8 correto no conteúdo
    for doc in docs:
        if doc.page_content:
            # Tentar corrigir problemas de encoding
            try:
                # Se tiver bytes, decodificar como UTF-8
                if isinstance(doc.page_content, bytes):
                    doc.page_content = doc.page_content.decode('utf-8', errors='ignore')
                # Normalizar texto para UTF-8
                doc.page_content = doc.page_content.encode('utf-8', errors='ignore').decode('utf-8')
            except:
                pass
    
    # 2. Divisão em chunks
    splitter = RecursiveCharacterTextSplitter(chunk_size=1000, chunk_overlap=200)
    chunks = splitter.split_documents(docs)
    print(f"   ✓ {len(chunks)} chunks criados")
    
    # 3. Adiciona metadata
    for chunk in chunks:
        chunk.metadata["source_file"] = Path(pdf_path).name
    
    # 4. Criar embeddings e adicionar ao Qdrant
    embeddings = OpenAIEmbeddings(model="text-embedding-3-small")
    
    try:
        # Conectar ao Qdrant
        client = QdrantClient(host=QDRANT_HOST, port=QDRANT_PORT)
        
        # Verificar se coleção existe
        collections = [col.name for col in client.get_collections().collections]
        
        if COLLECTION_NAME not in collections:
            print(f"   ⚠️  Criando nova coleção '{COLLECTION_NAME}'...")
            vectorstore = QdrantVectorStore.from_documents(
                chunks,
                embeddings,
                url=f"http://{QDRANT_HOST}:{QDRANT_PORT}",
                collection_name=COLLECTION_NAME,
            )
        else:
            # Adicionar à coleção existente
            vectorstore = QdrantVectorStore(
                client=client,
                collection_name=COLLECTION_NAME,
                embedding=embeddings
            )
            vectorstore.add_documents(chunks)
        
        print(f"   ✅ {len(chunks)} chunks carregados no Qdrant!")
        return True
    except Exception as e:
        print(f"   ❌ Erro: {e}")
        return False


def main():
    print("=" * 60)
    print("  CONKORD NEXUS - Upload Simples de Documentos")
    print("=" * 60)
    
    # Verificar API Key
    if not OPENAI_API_KEY:
        print("\n❌ ERRO: OPENAI_API_KEY não configurada no .env")
        sys.exit(1)
    
    # Determinar pasta
    if len(sys.argv) > 1:
        folder = Path(sys.argv[1])
    else:
        folder = Path(__file__).parent / "documents"
    
    if not folder.exists():
        print(f"\n❌ Pasta não encontrada: {folder}")
        sys.exit(1)
    
    # Encontrar PDFs
    pdfs = list(folder.glob("*.pdf"))
    
    if not pdfs:
        print(f"\n⚠️  Nenhum PDF encontrado em: {folder}")
        print("\n💡 Coloque seus PDFs na pasta 'documents/' e execute novamente.")
        sys.exit(0)
    
    print(f"\n📁 Pasta: {folder}")
    print(f"📊 Encontrados: {len(pdfs)} PDF(s)\n")
    
    # Listar PDFs
    for i, pdf in enumerate(pdfs, 1):
        print(f"  {i}. {pdf.name}")
    
    # Confirmar
    print("\n" + "-" * 60)
    resposta = input("Carregar todos os PDFs? (s/n): ").lower().strip()
    
    if resposta != 's':
        print("❌ Cancelado pelo user.")
        sys.exit(0)
    
    print("\n🚀 Iniciando upload...\n")
    
    # Processar cada PDF
    sucesso = 0
    falhas = 0
    
    for pdf in pdfs:
        if upload_pdf(str(pdf)):
            sucesso += 1
        else:
            falhas += 1
    
    # Resumo
    print("\n" + "=" * 60)
    print("  RESUMO")
    print("=" * 60)
    print(f"✅ Sucesso: {sucesso}")
    print(f"❌ Falhas: {falhas}")
    print(f"🔗 Dashboard: http://{QDRANT_HOST}:{QDRANT_PORT}/dashboard")
    print("=" * 60)


if __name__ == "__main__":
    main()
