"""
LangGraph agent workflow para processar queries do utilizador com RAG.

Este módulo define o workflow que:
1. Recebe a mensagem do utilizador
2. Busca contexto relevante no Qdrant vectorstore
3. Chama a LLM (OpenAI) com contexto para gerar resposta
4. Retorna resposta formatada com reasoning
"""

from typing import TypedDict, Annotated, Optional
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

    def retrieve_context(state: AgentState) -> AgentState:
        """
        Procura contexto relevante no vectorstore.

        Args:
            state: Estado atual do agente

        Returns:
            Estado atualizado com contexto recuperado
        """
        user_query = state["user_query"]
        
        if vectorstore is None:
            return {
                "retrieved_context": "",
                "reasoning": "Vectorstore não disponível. "
            }
        
        try:
            # Procura top 3 documentos mais relevantes
            docs = vectorstore.similarity_search(user_query, k=3)
            
            if docs:
                # Formatar contexto com fontes bem visíveis
                context_parts = []
                sources = []
                for i, doc in enumerate(docs, 1):
                    source = doc.metadata.get('source_file', 'Unknown')
                    sources.append(source)
                    context_parts.append(f"📄 **Documento {i}: {source}**\n{doc.page_content}")
                
                context = "\n\n---\n\n".join(context_parts)
                unique_sources = list(set(sources))
                reasoning = f"Recuperados {len(docs)} documentos relevantes: {', '.join(unique_sources)}. "
            else:
                context = ""
                reasoning = "Nenhum documento relevante encontrado. "
        except Exception as e:
            context = ""
            reasoning = f"Erro ao procurar contexto: {str(e)}. "
        
        return {
            "retrieved_context": context,
            "reasoning": reasoning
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
        
        # Construir mensagens
        messages = []
        
        # System message com instruções
        system_prompt = """Tu és um assistente inteligente da Conkord Nexus.
        
Sua função é ajudar funcionários com perguntas sobre procedimentos internos, 
configurações de produtos e requisitos de compliance.

Instruções:
- Use o contexto fornecido para responder às perguntas
- Se o contexto não contiver informação relevante, indique isso claramente
- Seja conciso e direto nas respostas
- **IMPORTANTE**: No final da sua resposta, sempre adicione uma seção "📚 Fontes:" listando os documentos utilizados
- Formato da fonte: "📄 [Nome do Documento]"
"""

        messages.append(SystemMessage(content=system_prompt))
        
        # Se houver contexto, adicionar
        if context:
            context_message = f"""Contexto relevante da documentação interna:

{context}

---

Com base no contexto acima, responda à seguinte pergunta:"""
            messages.append(HumanMessage(content=context_message))
        
        # Adicionar pergunta do utilizador
        messages.append(HumanMessage(content=user_query))
        
        # Chamar LLM
        response = llm.invoke(messages)
        
        # Extrair resposta e reasoning
        ai_message = response.content if hasattr(response, 'content') else str(response)
        
        # Extrair informações do modelo
        model_name = getattr(llm, 'model_name', None) or getattr(llm, 'model', 'gpt-4.1-nano')
        
        # Extrair token usage se disponível
        token_usage = {}
        if hasattr(response, 'response_metadata') and response.response_metadata:
            token_usage = response.response_metadata.get('token_usage', {})
        
        reasoning = (
            previous_reasoning +
            f"Query processada através do LangGraph com RAG. "
            f"Modelo: {model_name}. "
            f"Tokens utilizados: {token_usage if token_usage else 'N/A'}"
        )
        
        return {
            "messages": [AIMessage(content=ai_message)],
            "reasoning": reasoning
        }

    # Adicionar nós ao workflow
    workflow.add_node("retrieve", retrieve_context)
    workflow.add_node("process", process_query)
    
    # Definir fluxo: entrada -> retrieve -> process -> fim
    workflow.set_entry_point("retrieve")
    workflow.add_edge("retrieve", "process")
    workflow.add_edge("process", END)
    
    return workflow.compile()


def create_llm_instance(api_key: str, model: str = "gpt-4.1-nano", temperature: float = 0.7) -> ChatOpenAI:
    """
    Cria instância do ChatOpenAI configurada.

    Args:
        api_key: Chave da API OpenAI
        model: Nome do modelo a usar (default: gpt-4.1-nano)
        temperature: Temperatura para geração (default: 0.7)

    Returns:
        Instância configurada do ChatOpenAI
    """
    return ChatOpenAI(
        api_key=api_key,
        model=model,
        temperature=temperature,
    )

