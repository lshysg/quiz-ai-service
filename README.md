# quiz-ai-service

Сервис генерации тестовых вопросов по учебному материалу (лабораторная работа № 1, вариант 4).
Демонстрирует AI Gateway, абстракцию над LLM-провайдерами, guardrails и AI-ready структуру.

## Запуск

```bash
export LLM_ACTIVE_PROVIDER=internal   # или openai
export OPENAI_API_KEY=...             # только для openai
./mvnw spring-boot:run
```

Без ключей сервис работает на внутренней модели-заглушке (`internal`),
поэтому демо и тесты не требуют внешней сети.

## API

`POST /api/v1/quizzes/generate`

```json
{
  "material": "Java — объектно-ориентированный язык. JVM исполняет байт-код...",
  "topic": "Основы Java",
  "count": 3,
  "difficulty": "MEDIUM"
}
```

Ответ:

```json
{
  "topic": "Основы Java",
  "provider": "internal",
  "qualityScore": 1.0,
  "questions": [
    {
      "question": "Вопрос 1 по теме «Основы Java»: какое утверждение верно?",
      "options": ["...", "...", "...", "..."],
      "correctOptionIndex": 0,
      "explanation": "..."
    }
  ]
}
```

Ошибки: `400` — невалидный запрос, `502` — ответ модели не прошёл guardrails,
`503` — все провайдеры недоступны.

## Наблюдаемость

- метрики: `llm.requests{provider,status}`, `llm.latency{provider}` (`/actuator/metrics`);
- health: `/actuator/health`;
- логи содержат провайдера, номер попытки, длину промпта и latency, но не сам промпт.

## Структура

```
controller -> service -> AiGateway -> LlmClient -> client/OpenAiApiClient
                                          \-> InternalLlmClient
```

Подробные правила для AI-ассистента — в [README-AI.md](README-AI.md).
