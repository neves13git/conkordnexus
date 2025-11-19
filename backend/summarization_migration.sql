-- Migration: Adicionar suporte para Incremental Summarization
-- Data: 2025-11-18
-- Descrição: Adiciona campos para armazenar resumos incrementais das conversas

-- Adicionar coluna para armazenar o resumo incremental
ALTER TABLE conversations 
ADD COLUMN IF NOT EXISTS summary TEXT;

-- Adicionar coluna para rastrear até que sequência foi resumida
ALTER TABLE conversations 
ADD COLUMN IF NOT EXISTS summary_up_to_sequence INTEGER DEFAULT 0;

-- Comentários nas colunas
COMMENT ON COLUMN conversations.summary IS 'Resumo incremental das mensagens antigas (mantém contexto histórico)';
COMMENT ON COLUMN conversations.summary_up_to_sequence IS 'Última sequência de mensagem incluída no resumo (0 = nenhuma)';

-- Índice para queries de summarization
CREATE INDEX IF NOT EXISTS idx_conversations_summary_sequence 
ON conversations(summary_up_to_sequence) 
WHERE summary_up_to_sequence > 0;

-- Verificar resultado
SELECT 
    table_name,
    column_name,
    data_type,
    column_default
FROM information_schema.columns
WHERE table_name = 'conversations'
  AND column_name IN ('summary', 'summary_up_to_sequence')
ORDER BY ordinal_position;
