"""
Script para limpar a coleção do Qdrant.
Uso: python clear_qdrant.py
"""

import os
from dotenv import load_dotenv
from qdrant_client import QdrantClient

# Carregar .env
load_dotenv()

QDRANT_HOST = os.getenv("QDRANT_HOST", "localhost")
QDRANT_PORT = int(os.getenv("QDRANT_PORT", "6333"))
COLLECTION_NAME = os.getenv("QDRANT_COLLECTION_NAME", "conkord_knowledge")


def main():
    print("=" * 60)
    print("  CONKORD NEXUS - Limpar Coleção Qdrant")
    print("=" * 60)
    
    try:
        # Conectar ao Qdrant
        client = QdrantClient(host=QDRANT_HOST, port=QDRANT_PORT)
        
        # Verificar se a coleção existe
        collections = [col.name for col in client.get_collections().collections]
        
        if COLLECTION_NAME not in collections:
            print(f"\n⚠️  Coleção '{COLLECTION_NAME}' não existe.")
            print("✅ Nada para limpar!")
            return
        
        # Obter info da coleção
        collection_info = client.get_collection(COLLECTION_NAME)
        points_count = collection_info.points_count
        
        print(f"\n📊 Coleção: {COLLECTION_NAME}")
        print(f"📈 Documentos: {points_count}")
        print(f"🔗 Host: {QDRANT_HOST}:{QDRANT_PORT}")
        
        # Confirmar
        print("\n" + "-" * 60)
        print("⚠️  ATENÇÃO: Esta ação irá APAGAR todos os documentos!")
        resposta = input("Tem certeza que deseja continuar? (s/n): ").lower().strip()
        
        if resposta != 's':
            print("❌ Cancelado pelo utilizador.")
            return
        
        # Apagar coleção
        print(f"\n🗑️  A apagar coleção '{COLLECTION_NAME}'...")
        client.delete_collection(COLLECTION_NAME)
        
        print("\n" + "=" * 60)
        print("✅ Coleção apagada com sucesso!")
        print("=" * 60)
        print("\n💡 Agora pode fazer re-upload dos PDFs via:")
        print(f"   • Upload.html: http://localhost:8080/upload.html")
        print(f"   • Qdrant Dashboard: http://{QDRANT_HOST}:{QDRANT_PORT}/dashboard")
        print("=" * 60)
        
    except Exception as e:
        print(f"\n❌ Erro: {e}")
        import traceback
        traceback.print_exc()


if __name__ == "__main__":
    main()
