"""
LangGraph agent workflow para processar queries do utilizador com RAG.

Este módulo define o workflow que:
1. Recebe a mensagem do utilizador
2. Busca contexto relevante no Qdrant vectorstore
3. Chama a LLM (OpenAI) com contexto para gerar resposta
4. Retorna resposta formatada com reasoning
"""

from typing import TypedDict, Annotated, Optional, List, Dict
import operator

from langchain_openai import ChatOpenAI
from langchain_core.messages import HumanMessage, AIMessage, SystemMessage
from langchain_qdrant import QdrantVectorStore
from langgraph.graph import StateGraph, END


class AgentState(TypedDict):
    """Estado do agente durante o processamento."""
    messages: Annotated[list, operator.add]
    user_query: str
    reasoning: str
    retrieved_context: str
    history: List[Dict[str, str]]  # Histórico de mensagens anteriores
    prompt_tokens: int
    completion_tokens: int
    total_tokens: int
    model_name: str


def create_agent_workflow(llm: ChatOpenAI, vectorstore: Optional[QdrantVectorStore] = None) -> StateGraph:
    """
    Cria o workflow LangGraph para processar queries com RAG.

    Args:
        llm: Instância do ChatOpenAI configurada
        vectorstore: Vectorstore Qdrant para retrieval

    Returns:
        StateGraph configurado e compilado
    """
    workflow = StateGraph(AgentState)

    def is_greeting(query: str) -> bool:
        """Detecta se a query é APENAS um cumprimento ou interação social."""
        query_lower = query.lower().strip()
        
        # Lista de cumprimentos puros
        pure_greetings = [
            'bom dia', 'boa tarde', 'boa noite', 'olá', 'ola', 'olá!', 'ola!',
            'obrigado', 'obrigada', 'obrigado!', 'obrigada!', 'thanks', 'thank you',
            'tudo bem', 'tudo bem?', 'como estás', 'como está', 'como estás?', 'como está?',
            'como vai', 'como vai?', 'hi', 'hello', 'hey', 'tchau', 'adeus', 'até logo',
            'bom dia!', 'boa tarde!', 'boa noite!'
        ]
        
        # Verificar se é EXATAMENTE um cumprimento (não contém outras palavras relevantes)
        if query_lower in pure_greetings:
            return True
        
        # Se a query tem mais de 15 caracteres e contém palavras-chave de pedido, NÃO é cumprimento
        if len(query) > 15:
            request_keywords = [
                'receita', 'como', 'qual', 'quero', 'preciso', 'pode', 'podes', 
                'consegue', 'consegues', 'ajuda', 'informação', 'documento', 'me dá',
                'me dar', 'mostrar', 'explicar', 'dizer', 'saber'
            ]
            if any(keyword in query_lower for keyword in request_keywords):
                return False
        
        # Se chegou aqui, verifica se é cumprimento simples
        return any(greeting in query_lower for greeting in pure_greetings)
    
    def is_title_generation(query: str) -> bool:
        """Detecta se a query é um pedido de geração de título."""
        query_lower = query.lower().strip()
        title_indicators = [
            'crie um título',
            'criar título',
            'gere um título',
            'gerar título',
            'título para',
            'com base nest',  # "com base nestas perguntas"
            'máximo de caracteres',
            'máximo 40 caracteres',
            'máximo 50 caracteres',
            'resuma bem o tema'
        ]
        return any(indicator in query_lower for indicator in title_indicators)

    def retrieve_context(state: AgentState) -> AgentState:
        """
        Procura contexto relevante no vectorstore.
        Se for cumprimento, pula a busca.

        Args:
            state: Estado atual do agente

        Returns:
            Estado atualizado com contexto recuperado
        """
        user_query = state["user_query"]
        
        # Se for cumprimento OU geração de título, não busca contexto
        if is_greeting(user_query) or is_title_generation(user_query):
            return {
                "retrieved_context": "",
                "reasoning": "Cumprimento/Título detectado - sem busca no Qdrant. "
            }
        
        # Se vectorstore não disponível
        if vectorstore is None:
            return {
                "retrieved_context": "",
                "reasoning": "⚠️ Vectorstore não disponível - sem acesso aos documentos. "
            }
        
        try:
            # Buscar top 5 documentos com scores de similaridade
            docs_with_scores = vectorstore.similarity_search_with_score(user_query, k=5)
            
            if docs_with_scores and len(docs_with_scores) > 0:
                # Filtrar por threshold de relevância (opcional, depende da métrica do Qdrant)
                # Score mais baixo = mais similar (distância)
                relevant_docs = []
                sources_info = []
                
                for doc, score in docs_with_scores:
                    # Adicionar todos os documentos retornados (Qdrant já fez o ranking)
                    relevant_docs.append(doc)
                    source = doc.metadata.get('source_file', 'Documento desconhecido')
                    page = doc.metadata.get('page', 'N/A')
                    sources_info.append(f"{source} (pág. {page})")
                
                if relevant_docs:
                    # Formatar contexto de forma limpa
                    context_parts = []
                    
                    for i, doc in enumerate(relevant_docs, 1):
                        source = doc.metadata.get('source_file', 'Documento desconhecido')
                        page = doc.metadata.get('page', 'N/A')
                        
                        context_parts.append(
                            f"[DOCUMENTO {i}]\n"
                            f"Fonte: {source}\n"
                            f"Página: {page}\n"
                            f"Conteúdo:\n{doc.page_content}\n"
                        )
                    
                    context = "\n---\n".join(context_parts)
                    reasoning = f"✓ Encontrados {len(relevant_docs)} documentos: {', '.join(sources_info)}. "
                    
                    return {
                        "retrieved_context": context,
                        "reasoning": reasoning
                    }
            else:
                return {
                    "retrieved_context": "",
                    "reasoning": "⚠️ Nenhum documento relevante encontrado no Qdrant. "
                }
                
        except Exception as e:
            return {
                "retrieved_context": "",
                "reasoning": f"❌ Erro ao buscar documentos: {str(e)}. "
            }

    def process_query(state: AgentState) -> AgentState:
        """
        Processa a query do utilizador através da LLM com contexto RAG.

        Args:
            state: Estado atual do agente

        Returns:
            Estado atualizado com resposta da LLM
        """
        user_query = state["user_query"]
        context = state.get("retrieved_context", "")
        previous_reasoning = state.get("reasoning", "")
        history = state.get("history", [])
        
        # Detectar tipo de query
        is_greeting_query = is_greeting(user_query)
        is_title_query = is_title_generation(user_query)
        
        # Construir mensagens
        messages = []
        
        # System prompts diferentes para cada tipo de query
        if is_greeting_query:
            system_prompt = """És o assistente da Conkord Nexus.
Responde de forma educada, curta e profissional a cumprimentos e agradecimentos."""
        
        elif is_title_query:
            system_prompt = """És um assistente especializado em criar títulos concisos.
Gera APENAS o título pedido, sem explicações, sem aspas, sem formatação markdown.
Máximo de 50 caracteres, claro e descritivo."""
        
        else:
            system_prompt = """És o assistente da Conkord Nexus especializado em fornecer receitas e informações dos documentos internos.

TAREFA PRINCIPAL:
Quando te são fornecidos documentos, APRESENTA a informação que eles contêm de forma clara e organizada.

REGRAS:
1. Se os documentos contêm receitas ou informação → MOSTRA essa informação
2. Copia fielmente os ingredientes, quantidades e passos
3. Formata com Markdown (negrito, listas) para clareza
4. Cita no final: 📄 Nome_ficheiro.pdf

NÃO DIGAS que não tens informação se os documentos foram fornecidos.
Se recebes documentos, é porque eles são relevantes."""

        messages.append(SystemMessage(content=system_prompt))
        
        # Adicionar histórico (apenas para queries normais, não para títulos)
        if not is_title_query:
            recent_history = history[-3:] if len(history) > 3 else history
            for hist_msg in recent_history:
                role = hist_msg.get("role", "").lower()
                content = hist_msg.get("content", "")
                if role == "user":
                    messages.append(HumanMessage(content=content))
                elif role == "assistant":
                    messages.append(AIMessage(content=content))
        
        # Mensagem do utilizador
        if is_greeting_query or is_title_query:
            # Para cumprimentos e títulos, mensagem simples sem contexto
            messages.append(HumanMessage(content=user_query))
        
        else:
            # Para queries técnicas, incluir contexto se disponível
            if context and context.strip():
                user_message = f"""Pergunta do utilizador: {user_query}

Documentos encontrados:
{context}

Apresenta a informação dos documentos de forma clara e bem formatada.
Usa Markdown. Cita: 📄 Nome_ficheiro.pdf"""
            else:
                user_message = f"""Pergunta: {user_query}

Não foram encontrados documentos.
Responde: "Não encontrei informação sobre isso nos documentos internos.\""""
            
            messages.append(HumanMessage(content=user_message))
        
        # Chamar LLM
        try:
            response = llm.invoke(messages)
            ai_message = response.content if hasattr(response, 'content') else str(response)
            
            # Extrair informações do modelo
            model_name = getattr(llm, 'model_name', None) or getattr(llm, 'model', 'gpt-4o-mini')
            
            # Extrair token usage
            prompt_tokens = 0
            completion_tokens = 0
            total_tokens = 0
            
            if hasattr(response, 'response_metadata') and response.response_metadata:
                token_usage = response.response_metadata.get('token_usage', {})
                prompt_tokens = token_usage.get('prompt_tokens', 0)
                completion_tokens = token_usage.get('completion_tokens', 0)
                total_tokens = token_usage.get('total_tokens', 0)
            
            reasoning = (
                previous_reasoning +
                f"Resposta gerada. Modelo: {model_name}. "
                f"Tokens: {total_tokens} (prompt: {prompt_tokens}, completion: {completion_tokens})"
            )
            
            return {
                "messages": [AIMessage(content=ai_message)],
                "reasoning": reasoning,
                "prompt_tokens": prompt_tokens,
                "completion_tokens": completion_tokens,
                "total_tokens": total_tokens,
                "model_name": model_name
            }
        except Exception as e:
            error_msg = f"Erro ao processar consulta: {str(e)}"
            return {
                "messages": [AIMessage(content=error_msg)],
                "reasoning": previous_reasoning + f"❌ {error_msg}",
                "prompt_tokens": 0,
                "completion_tokens": 0,
                "total_tokens": 0,
                "model_name": "error"
            }

    # Adicionar nós ao workflow
    workflow.add_node("retrieve", retrieve_context)
    workflow.add_node("process", process_query)
    
    # Definir fluxo: entrada -> retrieve -> process -> fim
    workflow.set_entry_point("retrieve")
    workflow.add_edge("retrieve", "process")
    workflow.add_edge("process", END)
    
    return workflow.compile()


def create_llm_instance(api_key: str, model: str = "gpt-4o-mini", temperature: float = 0.2) -> ChatOpenAI:
    """
    Cria instância do ChatOpenAI configurada.

    Args:
        api_key: Chave da API OpenAI
        model: Nome do modelo a usar (default: gpt-4o-mini)
        temperature: Temperatura para geração (default: 0.2 para precisão com naturalidade)

    Returns:
        Instância configurada do ChatOpenAI
    """
    return ChatOpenAI(
        api_key=api_key,
        model=model,
        temperature=temperature,
    )
