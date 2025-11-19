"""
Script para testar a recuperação de documentos do Qdrant.
Uso: python test_retrieval.py "sua query aqui"
"""

import os
import sys
from dotenv import load_dotenv
from qdrant_client import QdrantClient
from langchain_openai import OpenAIEmbeddings
from langchain_qdrant import QdrantVectorStore

# Carregar .env
load_dotenv()

QDRANT_HOST = os.getenv("QDRANT_HOST", "localhost")
QDRANT_PORT = int(os.getenv("QDRANT_PORT", "6333"))
COLLECTION_NAME = os.getenv("QDRANT_COLLECTION_NAME", "conkord_knowledge")
OPENAI_API_KEY = os.getenv("OPENAI_API_KEY")


def test_retrieval(query: str):
    """Testa a recuperação de documentos."""
    print("=" * 80)
    print(f"  TESTE DE RECUPERAÇÃO - Query: '{query}'")
    print("=" * 80)
    
    try:
        # Conectar ao Qdrant
        client = QdrantClient(host=QDRANT_HOST, port=QDRANT_PORT)
        
        # Verificar coleção
        collections = [col.name for col in client.get_collections().collections]
        
        if COLLECTION_NAME not in collections:
            print(f"\n❌ Coleção '{COLLECTION_NAME}' não existe!")
            return
        
        # Obter info da coleção
        collection_info = client.get_collection(COLLECTION_NAME)
        print(f"\n📊 Coleção: {COLLECTION_NAME}")
        print(f"📈 Total de pontos: {collection_info.points_count}")
        
        # Tentar obter dimensão dos vetores
        try:
            if hasattr(collection_info.config.params.vectors, 'size'):
                print(f"📐 Dimensão dos vetores: {collection_info.config.params.vectors.size}")
            elif isinstance(collection_info.config.params.vectors, dict):
                # Qdrant pode retornar como dict
                for key, value in collection_info.config.params.vectors.items():
                    print(f"📐 Dimensão dos vetores ({key}): {value.get('size', 'N/A')}")
        except:
            print(f"📐 Dimensão dos vetores: (não disponível)")
        
        # Criar embeddings
        embeddings = OpenAIEmbeddings(
            openai_api_key=OPENAI_API_KEY,
            model="text-embedding-3-small"
        )
        
        # Criar vectorstore
        vectorstore = QdrantVectorStore(
            client=client,
            collection_name=COLLECTION_NAME,
            embedding=embeddings
        )
        
        print(f"\n🔍 A procurar por: '{query}'")
        print("-" * 80)
        
        # Testar similarity_search
        docs = vectorstore.similarity_search(query, k=5)
        
        if not docs:
            print("\n❌ Nenhum documento encontrado!")
            return
        
        print(f"\n✅ Encontrados {len(docs)} documentos:\n")
        
        for i, doc in enumerate(docs, 1):
            print(f"\n📄 Documento {i}:")
            print(f"   Fonte: {doc.metadata.get('source_file', 'Unknown')}")
            print(f"   Página: {doc.metadata.get('page', 'Unknown')}")
            print(f"   Conteúdo (primeiros 300 caracteres):")
            print(f"   {doc.page_content[:300]}...")
            print("-" * 80)
        
        # Testar com score
        print("\n\n🎯 TESTE COM SCORES:")
        print("-" * 80)
        docs_with_scores = vectorstore.similarity_search_with_score(query, k=5)
        
        for i, (doc, score) in enumerate(docs_with_scores, 1):
            relevance = (1 - score) * 100  # Converter distância em percentagem de relevância
            print(f"\n📄 Documento {i} - Relevância: {relevance:.1f}% (score: {score:.4f})")
            print(f"   Fonte: {doc.metadata.get('source_file', 'Unknown')}")
            print(f"   Primeiros 200 caracteres:")
            print(f"   {doc.page_content[:200]}...")
        
        print("\n" + "=" * 80)
        print("✅ Teste concluído!")
        print("=" * 80)
        
    except Exception as e:
        print(f"\n❌ Erro: {e}")
        import traceback
        traceback.print_exc()


def main():
    if len(sys.argv) < 2:
        print("\nUso: python test_retrieval.py \"sua query aqui\"")
        print("\nExemplos:")
        print("  python test_retrieval.py \"receita de bacalhau\"")
        print("  python test_retrieval.py \"pastéis de nata\"")
        sys.exit(1)
    
    query = " ".join(sys.argv[1:])
    test_retrieval(query)


if __name__ == "__main__":
    main()
