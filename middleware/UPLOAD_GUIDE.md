# Conkord Nexus - Guia Rápido de Upload

## Método 1: Script Simples (RECOMENDADO)

```powershell
# Colocar PDFs na pasta documents/
cd middleware
python upload_docs.py
```

## Método 2: Interface Web

```powershell
# 1. Iniciar middleware
cd middleware
uvicorn app:app --reload

# 2. Abrir upload.html no browser
# Arrastar PDFs para a área de upload
```

## Método 3: Via cURL

```powershell
curl -X POST http://localhost:8000/upload-pdf `
  -F "file=@C:\caminho\para\documento.pdf"
```

## Notas

- Apenas arquivos PDF
- API Key da OpenAI necessária no .env
- Qdrant deve estar a rodar dentro de um container pai conkordnexus com o PostgreSQL no comando (docker-compose up -d)
- O comando docker ps, verifica se os serviços estão a rodar dentro do docker