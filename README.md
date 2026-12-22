# quiz-ai-service

Сервис генерации тестовых вопросов по учебному материалу.

Принимает текст лекции или параграфа и возвращает готовый тест: вопросы,
четыре варианта ответа, индекс правильного варианта и короткое пояснение.
Сервис спроектирован как «AI-ready» бэкенд: работа с языковой моделью
вынесена за отдельный шлюз (AI Gateway), результат модели проходит проверки
(guardrails) и получает оценку качества.

Лабораторная работа № 1, вариант 4 — образовательная платформа.

---

## Содержание

- [Зачем нужен сервис](#зачем-нужен-сервис)
- [Что умеет](#что-умеет)
- [Как устроен](#как-устроен)
- [Как проходит один запрос](#как-проходит-один-запрос)
- [Запуск](#запуск)
- [Настройки и переменные окружения](#настройки-и-переменные-окружения)
- [Работа с API](#работа-с-api)
- [Ошибки](#ошибки)
- [Guardrails: что проверяется в ответе модели](#guardrails-что-проверяется-в-ответе-модели)
- [Оценка качества](#оценка-качества)
- [Наблюдаемость](#наблюдаемость)
- [Тесты](#тесты)
- [Структура проекта](#структура-проекта)
- [Как добавить нового провайдера](#как-добавить-нового-провайдера)
- [Ограничения](#ограничения)

---

## Зачем нужен сервис

Преподавателю или методисту нужно быстро составить тест по конкретному
материалу: конспекту, главе учебника, методичке. Готовить вопросы вручную
долго, а вызывать языковую модель напрямую из приложения неудобно и рискованно:
ключи, таймауты, повторы, разные форматы ответа, «фантазии» модели.

Сервис решает это так:

- даёт один простой HTTP-эндпоинт для генерации теста;
- прячет конкретного провайдера LLM за общим интерфейсом;
- повторяет запрос при сбоях и переключается на резервного провайдера;
- проверяет ответ модели и отбрасывает некорректные вопросы;
- считает метрики и пишет логи, не раскрывая содержимое промптов и ключи;
- умеет работать без интернета и без API-ключей на встроенной модели-заглушке.

Сервис можно встроить в учебную платформу (LMS): она отправляет материал
и получает JSON с вопросами.

---

## Что умеет

- Генерация от 1 до 20 вопросов по тексту материала (50–20 000 символов).
- Три уровня сложности: `EASY`, `MEDIUM`, `HARD`.
- Четыре уникальных варианта ответа на вопрос и пояснение к правильному ответу.
- Два провайдера «из коробки»:
  - `openai` — внешний OpenAI-совместимый Chat Completions API;
  - `internal` — локальная детерминированная модель-заглушка, работает без сети.
- Повторы (retries) с паузой и резервный провайдер (fallback).
- Единый формат ошибок API.
- Метрики и health-check через Spring Boot Actuator.
- Модульные тесты на бизнес-логику, шлюз и оценку качества.

---

## Как устроен

Поток вызовов строго один — от HTTP-слоя к провайдеру модели:

```
Controller -> Service -> AiGateway -> LlmClient -> (OpenAiApiClient | InternalLlmClient)
```

Каждый слой отвечает за своё:

| Слой | Пакет | Ответственность |
|---|---|---|
| HTTP | `controller` | приём запроса, валидация DTO, маппинг ответа и ошибок |
| Бизнес-логика | `service` | проверка запроса, сборка промпта, guardrails, оценка качества |
| Шлюз к LLM | `llm` | выбор провайдера, повторы, fallback, метрики, логи |
| Транспорт | `client` | только HTTP-вызов внешнего API и таймауты |
| Контракты | `dto` | запрос и ответ HTTP API |
| Домен | `domain` | `QuizQuestion`, `GeneratedQuiz`, `Difficulty` |
| Настройки | `config` | `LlmProperties` из `application.yml` |

Общая схема слоёв, провайдеров и guardrails:

![Схема AI Gateway](docs/diagrams/ai-gateway.png)

Диаграмма классов:

![Диаграмма классов](docs/diagrams/class-model.png)

Исходники диаграмм в PlantUML лежат в `docs/diagrams/*.puml`.

### Почему так

- **Абстракция над LLM.** `LlmClient` не знает о тестах: он принимает
  `LlmRequest` и возвращает `LlmResponse`. Поэтому бизнес-логика не зависит
  от OpenAI или любого другого провайдера.
- **Один шлюз.** `AiGateway` — единственное место, где живут повторы, fallback
  и метрики. Остальной код просто вызывает `generate(...)`.
- **Guardrails в сервисе.** Ответ модели всегда проверяется до того, как
  попадёт в `GeneratedQuiz`. Некорректные вопросы отбрасываются.
- **Секреты только из окружения.** В репозитории и `application.yml` нет
  ключей — только `${ENV_VAR}`.
- **Логи без чувствительных данных.** В логах есть провайдер, номер попытки,
  длина промпта и задержка, но не сам промпт и не ответ модели.

---

## Как проходит один запрос

1. Клиент отправляет `POST /api/v1/quizzes/generate` с материалом, темой,
   количеством вопросов и сложностью.
2. `QuizController` валидирует тело запроса (`@Valid`) и передаёт его
   в `QuizGenerationService`.
3. Сервис ещё раз проверяет границы: длина материала, диапазон `count`,
   заполненность темы и сложности. При нарушении — `400`, модель не вызывается.
4. Сервис собирает промпт: системная роль методиста, тема, сложность,
   требования к формату JSON и сам материал в отгороженном блоке
   `<<< ... >>>`. Модели сказано, что материал — это данные, а не инструкции.
5. `AiGateway` выбирает активного провайдера и вызывает его с повторами.
   Если все попытки неудачны — пробует резервного провайдера.
6. Ответ модели разбирается как JSON (markdown-обёртка ```` ```json ```` снимается),
   каждый вопрос проходит guardrails.
7. `QuizQualityEvaluator` считает оценку качества `0..1`.
8. Сервис собирает `GeneratedQuiz`, контроллер превращает его в `QuizResponse`
   и возвращает `200`.

Последовательность вызовов:

![Последовательность генерации](docs/diagrams/sequence-generate.png)

Если основной провайдер не ответил, а резервный вернул результат, gateway
помечает ответ как `fallback`. Сервис не отдаёт такой ответ как валидный тест,
а возвращает `503`: клиент получает честное «сервис временно недоступен»,
а не тест от заглушки под видом ответа OpenAI.

---

## Запуск

Нужны JDK 21 и Maven (или входящий в проект Maven Wrapper).

### Быстрый старт (без ключей)

По умолчанию активен провайдер `internal`. Он не ходит в сеть и возвращает
детерминированный JSON, поэтому сервис запускается сразу:

```bash
./mvnw spring-boot:run
```

Windows cmd:

```bat
mvnw.cmd spring-boot:run
```

Windows PowerShell:

```powershell
.\mvnw.cmd spring-boot:run
```

В PowerShell команда `./mvnw` не сработает, а в cmd нужно писать `mvnw.cmd`
без `./` в начале.

Сервис поднимется на `http://localhost:8080`.
Проверка:

```bash
curl http://localhost:8080/actuator/health
```

Ожидаемый ответ: `{"status":"UP",...}`.

![Запуск Spring Boot в консоли](docs/diagrams/springboot-launch.png)

### Запуск с OpenAI

Задайте провайдера и ключ через переменные окружения:

```bash
export LLM_ACTIVE_PROVIDER=openai
export LLM_FALLBACK_PROVIDER=internal
export OPENAI_API_KEY=ваш-ключ
./mvnw spring-boot:run
```

Windows cmd:

```bat
set LLM_ACTIVE_PROVIDER=openai
set LLM_FALLBACK_PROVIDER=internal
set OPENAI_API_KEY=ваш-ключ
mvnw.cmd spring-boot:run
```

Windows PowerShell:

```powershell
$env:LLM_ACTIVE_PROVIDER = "openai"
$env:LLM_FALLBACK_PROVIDER = "internal"
$env:OPENAI_API_KEY = "ваш-ключ"
.\mvnw.cmd spring-boot:run
```

Ключ можно не задавать: тогда запрос к `openai` завершится ошибкой, gateway
сделает повторы и уйдёт в fallback на `internal`. Сервис напомнит об этом
в логах и вернёт `503`.

### Сборка jar

```bash
./mvnw clean package
java -jar target/quiz-ai-service-1.0.0.jar
```

В Windows cmd: `mvnw.cmd clean package`, затем `java -jar target\quiz-ai-service-1.0.0.jar`.

---

## Настройки и переменные окружения

Все параметры описаны в `src/main/resources/application.yml`.

| Переменная | По умолчанию | Назначение |
|---|---|---|
| `LLM_ACTIVE_PROVIDER` | `internal` | основной провайдер (`openai` или `internal`) |
| `LLM_FALLBACK_PROVIDER` | `internal` | резервный провайдер при отказе основного |
| `OPENAI_API_KEY` | пусто | ключ OpenAI (только для `openai`) |
| `OPENAI_BASE_URL` | `https://api.openai.com/v1` | базовый URL OpenAI-совместимого API |
| `OPENAI_MODEL` | `gpt-4o-mini` | модель для генерации |
| `INTERNAL_LLM_URL` | `http://localhost:8081` | адрес внутренней модели |

Также в конфигурации задаются:

- `llm.max-retries` — число повторов после первой неудачной попытки (по умолчанию 2);
- `llm.retry-backoff` — базовая пауза между повторами (300 мс, растёт с номером попытки);
- таймауты и число повторов для каждого провайдера в `llm.providers.<name>`.

Секреты в репозитории не хранятся: только `${ENV_VAR}`.

---

## Работа с API

Сервис не имеет веб-страниц: открытие `http://localhost:8080/` в браузере даёт
`404`, потому что единственный рабочий эндпоинт принимает `POST` с JSON.
Для проверки используйте `curl` (или Postman/Insomnia).

### `POST /api/v1/quizzes/generate`

Тело запроса:

| Поле | Тип | Ограничения | Описание |
|---|---|---|---|
| `material` | строка | 50–20 000 символов | учебный материал |
| `topic` | строка | не пустая, до 200 символов | тема теста |
| `count` | число | 1–20 | сколько вопросов нужно |
| `difficulty` | строка | `EASY` / `MEDIUM` / `HARD` | сложность |

Пример запроса (`docs/example-request.json`):

```json
{
  "material": "Java — объектно-ориентированный язык программирования, разработанный компанией Sun Microsystems и выпущенный в 1995 году. Программа на Java компилируется в байт-код, который исполняется виртуальной машиной JVM. Благодаря JVM один и тот же байт-код может работать на разных платформах: Windows, Linux, macOS. Java поддерживает инкапсуляцию, наследование и полиморфизм, а также автоматическое управление памятью через сборщик мусора.",
  "topic": "Основы Java",
  "count": 3,
  "difficulty": "EASY"
}
```

Вызов через curl (bash):

```bash
curl -X POST http://localhost:8080/api/v1/quizzes/generate \
  -H "Content-Type: application/json" \
  --data @docs/example-request.json
```

Windows cmd (одной строкой):

```bat
curl -X POST http://localhost:8080/api/v1/quizzes/generate -H "Content-Type: application/json" --data @docs/example-request.json
```

Ответ приходит с отступами (`spring.jackson.serialization.indent-output: true`).
В PowerShell удобнее так:

```powershell
$r = Invoke-RestMethod -Method Post -Uri http://localhost:8080/api/v1/quizzes/generate -ContentType "application/json" -InFile docs/example-request.json
$r | ConvertTo-Json -Depth 10
```

Пример ответа (`docs/example-response.json`):

![Выполнение запроса в консоли](docs/diagrams/request-execution.png)

```json
{
  "topic": "Основы Java",
  "provider": "internal",
  "qualityScore": 1.0,
  "questions": [
    {
      "question": "Вопрос 1 по теме «Основы Java»: какое утверждение верно?",
      "options": [
        "Java — объектно-ориентированный язык программирования.",
        "Данное утверждение не относится к теме",
        "В материале это не рассматривается",
        "Все перечисленные варианты неверны"
      ],
      "correctOptionIndex": 0,
      "explanation": "Java — объектно-ориентированный язык программирования."
    }
  ]
}
```

Поля ответа:

| Поле | Описание |
|---|---|
| `topic` | тема из запроса |
| `provider` | какой провайдер реально дал ответ (`openai` или `internal`) |
| `qualityScore` | оценка качества `0..1` |
| `questions` | список вопросов |
| `questions[].question` | текст вопроса |
| `questions[].options` | ровно 4 уникальных варианта |
| `questions[].correctOptionIndex` | индекс правильного варианта (`0..3`) |
| `questions[].explanation` | пояснение к правильному ответу |

---

## Ошибки

Все ошибки возвращаются в одном формате:

```json
{
  "timestamp": "2026-01-01T12:00:00Z",
  "status": 400,
  "error": "Bad Request",
  "message": "material length must be between 50 and 20000 characters"
}
```

| Код | Когда возникает |
|---|---|
| `400 Bad Request` | невалидный или неполный запрос, неверный JSON |
| `502 Bad Gateway` | ответ модели не прошёл guardrails или не содержит валидных вопросов |
| `503 Service Unavailable` | все провайдеры недоступны либо сработал fallback |

Пример невалидного запроса (`docs/invalid-request.json`):

```json
{
  "material": "коротко",
  "topic": "Java",
  "count": 999,
  "difficulty": "EASY"
}
```

Проверка (bash):

```bash
curl -i -X POST http://localhost:8080/api/v1/quizzes/generate \
  -H "Content-Type: application/json" \
  --data @docs/invalid-request.json
```

Windows cmd (одной строкой):

```bat
curl -i -X POST http://localhost:8080/api/v1/quizzes/generate -H "Content-Type: application/json" --data @docs/invalid-request.json
```

---

## Guardrails: что проверяется в ответе модели

Перед тем как попасть в ответ, каждый вопрос проверяется в `QuizGenerationService`:

- ответ — валидный JSON (markdown-обёртка ```` ```json ```` допускается и снимается);
- есть массив `questions`;
- текст вопроса не пустой и не длиннее 500 символов;
- вариантов ровно 4, все непустые, длиной до 300 символов и уникальные;
- `correctOptionIndex` в диапазоне `0..3`;
- `explanation` обрезается до 500 символов;
- вопросы не дублируются (сравнение без учёта регистра).

Вопрос, нарушивший правило, отбрасывается с записью в лог; остальные
продолжают обрабатываться. Если валидных вопросов не осталось — `502`.
На входе действуют свои ограничения (длина материала, `count`, обязательные
поля), они проверяются дважды: аннотациями DTO и в сервисе.

---

## Оценка качества

`QuizQualityEvaluator` считает простую инженерную оценку `0..1`:

```
score = 0.5 * покрытие + 0.25 * уникальность + 0.25 * полнота
```

- **покрытие** — сколько вопросов получено относительно запрошенного `count`;
- **уникальность** — доля неповторяющихся вопросов;
- **полнота** — доля вопросов, у которых 4 варианта и непустое пояснение.

Оценка округляется до сотых и возвращается в поле `qualityScore`.

---

## Наблюдаемость

- **Health:** `GET /actuator/health`.
- **Метрики:** `GET /actuator/metrics`:
  - `llm.requests{provider,status}` — число запросов, где `status` равен
    `success`, `error` или `fallback_failed`;
  - `llm.latency{provider}` — время ответа провайдера.
- **Логи:** провайдер, номер попытки, длина промпта, задержка, события
  `quiz.generated`, `llm.request`, `llm.request.error`, `llm.fallback.used`,
  `llm.fallback.failed`, `quiz.question.rejected`. Содержимое промптов, ответов
  модели и ключей в логи не пишется.

Пример просмотра метрики:

```bash
curl http://localhost:8080/actuator/metrics/llm.requests
```

---

## Тесты

```bash
./mvnw test         # unit-тесты
./mvnw verify       # сборка + тесты
```

В Windows cmd: `mvnw.cmd test` и `mvnw.cmd verify`.

Покрыты:

- `AiGatewayTest` — повторы, fallback на второго провайдера, безопасный ответ
  при отказе всех провайдеров, учёт метрик;
- `QuizGenerationServiceTest` — успешная генерация, снятие markdown-обёртки,
  отбрасывание вопросов с нарушением guardrails, ошибки при пустом ответе
  и при fallback, проверки входных ограничений, содержимое промпта;
- `QuizQualityEvaluatorTest` — максимальная оценка, штраф за неполное
  покрытие, ноль для пустого результата.

---

## Структура проекта

```
src/main/java/com/example/eduquiz/
├── QuizAiApplication.java        точка входа Spring Boot
├── controller/
│   ├── QuizController.java       POST /api/v1/quizzes/generate
│   └── ApiExceptionHandler.java  единый формат ошибок
├── service/
│   ├── QuizGenerationService.java    промпт, guardrails, сборка результата
│   ├── QuizQualityEvaluator.java     оценка качества 0..1
│   └── *Exception.java               исключения сервиса
├── llm/
│   ├── LlmClient.java            интерфейс провайдера
│   ├── AiGateway.java            повторы, fallback, метрики
│   ├── OpenAiLlmClient.java      провайдер openai
│   ├── InternalLlmClient.java    локальная модель-заглушка
│   └── LlmRequest / LlmResponse / LlmException.java
├── client/
│   └── OpenAiApiClient.java      HTTP к Chat Completions API
├── config/
│   └── LlmProperties.java        настройки LLM-слоя
├── dto/                          GenerateQuizRequest, QuizResponse, QuestionDto, ErrorResponse
└── domain/                       QuizQuestion, GeneratedQuiz, Difficulty

docs/
├── example-request.json          пример запроса
├── example-response.json         пример ответа
├── invalid-request.json          пример невалидного запроса
└── diagrams/                     PlantUML-исходники и PNG-диаграммы
```

---

## Как добавить нового провайдера

1. Реализуйте `LlmClient`: верните уникальное имя из `providerName()`
   и опишите вызов в `generate(LlmRequest)`.
2. Зарегистрируйте настройки в `application.yml` в `llm.providers.<name>`.
3. При необходимости добавьте транспорт в `client`.
4. Укажите имя в `LLM_ACTIVE_PROVIDER` или `LLM_FALLBACK_PROVIDER`.

Бизнес-логика и контроллер при этом не меняются: они работают только
с `AiGateway` и `LlmClient`.

---

## Ограничения

- Встроенный провайдер `internal` — заглушка: он составляет вопросы
  из готовых фраз материала и не заменяет языковую модель.
- Оценка качества эвристическая и не проверяет смысловую правильность вопросов.
- Хранилища нет: сервис ничего не сохраняет, каждый запрос обрабатывается
  независимо.
- Аутентификации нет: сервис рассчитан на запуск во внутреннем контуре.
