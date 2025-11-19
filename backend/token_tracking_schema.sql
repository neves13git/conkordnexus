-- ============================================
-- Token Usage Tracking Schema
-- ============================================
-- Tabela para rastrear consumo de tokens por request ao LLM
-- Permite monitorização de custos e usage patterns

CREATE TABLE token_usage (
    id BIGSERIAL PRIMARY KEY,
    
    -- Identificação
    user_uuid VARCHAR(36) NOT NULL,
    conversation_id BIGINT,
    
    -- Tipo de operação
    endpoint VARCHAR(50) NOT NULL,  -- 'chat', 'title_generation', 'summarization'
    
    -- Métricas de tokens
    prompt_tokens INT NOT NULL DEFAULT 0,
    completion_tokens INT NOT NULL DEFAULT 0,
    total_tokens INT NOT NULL DEFAULT 0,
    
    -- Informação do modelo
    model VARCHAR(50) NOT NULL,  -- 'gpt-4-turbo', 'gpt-4.1-nano', etc
    
    -- Custo estimado (baseado no pricing da OpenAI)
    cost_eur DECIMAL(10, 6) DEFAULT 0.0,
    
    -- Timestamp
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    
    -- Foreign keys
    CONSTRAINT fk_user FOREIGN KEY (user_uuid) REFERENCES users(uuid) ON DELETE CASCADE,
    CONSTRAINT fk_conversation FOREIGN KEY (conversation_id) REFERENCES conversations(id) ON DELETE SET NULL
);

-- Índices para queries rápidas
CREATE INDEX idx_token_usage_user ON token_usage(user_uuid, created_at DESC);
CREATE INDEX idx_token_usage_conversation ON token_usage(conversation_id);
CREATE INDEX idx_token_usage_endpoint ON token_usage(endpoint);
CREATE INDEX idx_token_usage_created_at ON token_usage(created_at DESC);

-- Índice composto para queries mensais por utilizador
CREATE INDEX idx_token_usage_user_monthly ON token_usage(user_uuid, DATE_TRUNC('month', created_at));

-- Comentários descritivos
COMMENT ON TABLE token_usage IS 'Rastreamento de consumo de tokens LLM para monitorização de custos';
COMMENT ON COLUMN token_usage.prompt_tokens IS 'Tokens enviados ao LLM (input)';
COMMENT ON COLUMN token_usage.completion_tokens IS 'Tokens recebidos do LLM (output)';
COMMENT ON COLUMN token_usage.total_tokens IS 'Soma de prompt_tokens + completion_tokens';
COMMENT ON COLUMN token_usage.cost_eur IS 'Custo estimado em EUR baseado no pricing do modelo';

-- View para análise mensal por utilizador
CREATE OR REPLACE VIEW monthly_token_usage AS
SELECT 
    user_uuid,
    DATE_TRUNC('month', created_at) AS month,
    endpoint,
    COUNT(*) AS requests,
    SUM(prompt_tokens) AS total_prompt_tokens,
    SUM(completion_tokens) AS total_completion_tokens,
    SUM(total_tokens) AS total_tokens,
    SUM(cost_eur) AS total_cost_eur,
    AVG(total_tokens) AS avg_tokens_per_request
FROM token_usage
GROUP BY user_uuid, DATE_TRUNC('month', created_at), endpoint
ORDER BY month DESC, total_cost_eur DESC;

-- View para top consumers
CREATE OR REPLACE VIEW top_token_consumers AS
SELECT 
    u.username,
    t.user_uuid,
    COUNT(*) AS total_requests,
    SUM(t.total_tokens) AS total_tokens,
    SUM(t.cost_eur) AS total_cost_eur,
    MAX(t.created_at) AS last_activity
FROM token_usage t
JOIN users u ON t.user_uuid = u.uuid
WHERE t.created_at >= CURRENT_DATE - INTERVAL '30 days'
GROUP BY u.username, t.user_uuid
ORDER BY total_cost_eur DESC
LIMIT 100;

-- Queries úteis para análise:

-- 1. Consumo total por utilizador (último mês)
-- SELECT user_uuid, SUM(total_tokens) as tokens, SUM(cost_eur) as cost 
-- FROM token_usage 
-- WHERE created_at >= CURRENT_DATE - INTERVAL '30 days'
-- GROUP BY user_uuid 
-- ORDER BY tokens DESC;

-- 2. Consumo por endpoint
-- SELECT endpoint, COUNT(*) as requests, AVG(total_tokens) as avg_tokens
-- FROM token_usage
-- GROUP BY endpoint;

-- 3. Evolução diária de custos
-- SELECT DATE(created_at) as day, SUM(cost_eur) as daily_cost
-- FROM token_usage
-- GROUP BY DATE(created_at)
-- ORDER BY day DESC
-- LIMIT 30;
