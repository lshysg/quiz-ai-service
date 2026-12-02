package com.example.eduquiz.llm;

/**
 * Единственная точка интеграции с провайдерами LLM.
 * Бизнес-логика знает только этот интерфейс и не зависит от OpenAI и т.п.
 */
public interface LlmClient {

    /** Уникальное имя провайдера, например "openai" или "internal". */
    String providerName();

    /**
     * Сгенерировать ответ.
     *
     * @throws LlmException при сетевой ошибке, таймауте или невалидном ответе
     */
    LlmResponse generate(LlmRequest request);
}
