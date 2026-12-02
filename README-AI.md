# README-AI.md — правила работы AI-ассистента с проектом

Проект: `quiz-ai-service` — Spring Boot-сервис генерации тестовых вопросов
по учебному материалу (вариант 4, образовательная платформа).
Стек: Java 21, Spring Boot 3.3, Maven, JUnit 5, Mockito, Micrometer.

## 1. Карта слоёв

| Пакет | Ответственность | Можно |
|---|---|---|
| `controller` | HTTP, валидация DTO (`@Valid`), маппинг в ответ | вызывать только `service` |
| `service` | бизнес-логика, guardrails, prompt engineering, оценка качества | вызывать `AiGateway` |
| `client` | транспорт к внешним API (HTTP, timeouts) | только HTTP-детали |
| `llm` | `LlmClient`, реализации провайдеров, `AiGateway` | вызывать `client` |
| `dto` | request/response контракты | без JPA и доменной логики |
| `domain` | доменные модели (`QuizQuestion`, `GeneratedQuiz`) | без Spring/Jackson-аннотаций |
| `config` | `@ConfigurationProperties`, бины | без бизнес-логики |

Поток вызовов строго один:

```
Controller -> Service -> AiGateway -> LlmClient -> (OpenAiApiClient | внутренняя модель)
```

## 2. Разрешено

- создавать и изменять DTO только в пакете `dto`;
- добавлять бизнес-логику только в `service`;
- вызывать внешние HTTP API только из `client`;
- добавлять новых провайдеров только как реализацию `LlmClient`
  с уникальным `providerName()`, регистрируя их в `application.yml`;
- писать unit-тесты для `service` и `llm` с моками/фейками зависимостей;
- добавлять метрики через `MeterRegistry` и структурные логи без содержимого промптов;
- обновлять `README-AI.md` и OpenAPI-описание при изменении публичного API.

## 3. Запрещено

- хранить секреты (API-ключи, пароли, токены) в `application.yml`, коде, тестах
  и коммитах — только `${ENV_VAR}` и `.env.example` с заглушками;
- вызывать `RestClient`/`WebClient`/LLM из `controller` или `service` напрямую;
- добавлять зависимость бизнес-логики от `OpenAiApiClient` или OpenAI-специфичных типов;
- смешивать доменную модель и DTO (не возвращать `QuizQuestion` из контроллера);
- логировать промпт, ответ модели, ключи и персональные данные;
- увеличивать лимиты (`count`, длина материала) без обновления guardrails и тестов;
- удалять или отключать тесты ради успешной сборки;
- менять публичный API (`/api/v1/quizzes/generate`) без обновления документации и тестов.

## 4. Инварианты, которые нельзя нарушать

1. `LlmClient` не знает о квизах — он принимает `LlmRequest` и возвращает `LlmResponse`.
2. `AiGateway` — единственная точка вызова LLM; retries, fallback и метрики только там.
3. Ответ модели всегда проходит guardrails в `QuizGenerationService`:
   JSON-формат, ровно 4 уникальных варианта, корректный `correctOptionIndex`,
   отсутствие дублей, ограничение длины.
4. `fallback`-ответ gateway никогда не отдаётся как валидный тест — только HTTP 503.
5. Ошибки наружу отдаются в формате `ErrorResponse` через `ApiExceptionHandler`.

## 5. Команды

```bash
./mvnw test          # unit-тесты
./mvnw verify        # сборка + тесты
./mvnw spring-boot:run
```

## 6. Что проверить перед завершением задачи

- `mvn test` зелёный;
- нет секретов в диффе (`git grep -i "sk-"`);
- Controller не импортирует `llm.*` и `client.*`;
- новые поля API отражены в DTO, тестах и документации.
