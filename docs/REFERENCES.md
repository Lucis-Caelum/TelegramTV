# TelegramTV — литература и источники

Этот список разделяет источники, которые упоминались в предыдущей работе, и официальные ссылки, добавленные/перепроверенные при подготовке handoff 2026-12-15. Не утверждать, что материал полностью прочитан, если это не подтверждено.

## A. Источники, реально упоминавшиеся в предыдущей UX/UI работе

### 1. Alan Cooper — Goal-Directed Design

В рабочем обсуждении 0.2.0 упоминались принципы Goal-Directed Design и сценарии из глав 10–11 книги Купера. Поиск личного контекста указывает на доступные фрагменты/выдержки, а не на подтверждённое прочтение всей книги.

Библиографический ориентир:
- Alan Cooper, Robert Reimann, David Cronin, Christopher Noessel, *About Face: The Essentials of Interaction Design*, 4th edition, Wiley, 2014.
- Каталог издателя: https://www.wiley.com/en-us/About+Face%3A+The+Essentials+of+Interaction+Design%2C+4th+Edition-p-9781118766576

Использовать как основу для сценариев, целей пользователей, последовательности действий и согласованности интерфейса. Перед точным цитированием проверить конкретное издание и страницы.

### 2. Android TV — официальные рекомендации по D-pad и focus

В прошлой работе использовались официальные рекомендации Android TV о D-pad, фокусе и прокручиваемых списках. См. раздел B ниже: Navigation on TV, Focus system, TV app quality.

### 3. «Психбольница в руках пациентов»

Пользователь отдельно указал эту книгу как обязательный источник для будущей работы над UX/UI. По доступной истории предыдущий ассистент прямо уточнил, что полный текст книги не был доступен и книга не была прочитана целиком. Поэтому нельзя приписывать ей конкретные выводы или цитаты.

**План:** пользователь собирается загрузить книгу в Project. После загрузки:
1. открыть именно загруженный файл;
2. изучить структуру и тезисы;
3. выписать релевантные принципы с номерами страниц/разделов;
4. отделить тезисы автора от интерпретации для интерфейса TelegramTV;
5. дополнить этот документ точными цитатами/ссылками на страницы, не выдумывая их.

## B. Официальная документация, добавленная и проверенная при создании handoff

### Android TV / Android Developers

- [Navigation on TV](https://developer.android.com/design/ui/tv/guides/foundations/navigation-on-tv) — D-pad, Back, предсказуемая навигация, минимизация лишних уровней.
- [Focus system](https://developer.android.com/design/ui/tv/guides/styles/focus-system) — состояния фокуса и визуальные индикаторы.
- [TV app quality](https://developer.android.com/docs/quality-guidelines/tv-app-quality) — требования к читаемости, landscape, D-pad, manifest и качеству TV-приложения.
- [Build adaptive apps for TV](https://developer.android.com/develop/adaptive-apps/guides/tv/build-adaptive-apps-for-tv) — крупный экран, D-pad, 10-foot UI.
- [TV navigation training](https://developer.android.com/training/tv/get-started/navigation) — практическое поведение контроллера и проверка навигации.

### Telegram / TDLib

- [Telegram Database Library (TDLib)](https://core.telegram.org/tdlib/) — назначение TDLib, свойства и официальные ссылки.
- [TDLib documentation](https://core.telegram.org/tdlib/docs/index.html) — API, интерфейсы, методы и классы.
- [Getting started with TDLib](https://core.telegram.org/tdlib/getting-started) — асинхронная модель запросов/ответов и базовые концепции.
- [Telegram API](https://core.telegram.org/api) — общая документация Telegram API.
- [Telegram API development tools](https://my.telegram.org/apps) — получение API ID и API Hash. Не публиковать API Hash.

### GitHub / проект

- [TelegramTV repository](https://github.com/Lucis-Caelum/TelegramTV)
- [Releases](https://github.com/Lucis-Caelum/TelegramTV/releases)
- [Actions](https://github.com/Lucis-Caelum/TelegramTV/actions)
- [Workflow build-apk.yml](https://github.com/Lucis-Caelum/TelegramTV/actions/workflows/build-apk.yml)

## C. Источники, которые НЕ следует выдавать за уже изученные

- Никакие дополнительные сайты с UX/UI статьями не были надёжно восстановлены по истории переписки: точные названия/URL отсутствуют в доступной записи. Не придумывать задним числом список якобы прочитанных ресурсов.
- Telegram Desktop можно использовать как функциональный и поведенческий референс, но не заявлять о проведённом полном аудите его интерфейса, если такой аудит не сделан.
- «Психбольница в руках пациентов» пока не является прочитанным источником: ждём файл от пользователя.

## D. Правило ссылок и цитирования

В новых UX/UI и технических решениях:
- сначала использовать официальные документы Android/Telegram;
- отмечать дату доступа к изменяемой документации;
- для книг указывать издание и страницы;
- не смешивать требования Android TV с субъективными дизайнерскими решениями;
- не выдавать выводы модели за прямые цитаты источника.
