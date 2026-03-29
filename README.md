RAMApp

ФИО: Бородина Полина Андреевна  
Группа: Б9123-09.03.03пикд


Реактивная архитектура построена на 6+ независимых источниках данных:

1. Selected Filters (StateFlow) - фильтры от пользователя
	- status, species, gender, type
	- combine переоценивает при смене фильтра

2. Current Page (StateFlow) - текущая страница пагинации
	- Синхронизирует API загрузку по страницам
	- nextPage() / prevPage() обновляют StateFlow

3. Refresh Trigger (SharedFlow) - пользовательский refresh/retry action
	- Срабатывает на retry() или при нажатии refresh

4. Show Only Favorites (StateFlow из DataStore) - сохраняемое пользовательское предпочтение
	- Фильтрует результаты в реальном времени

5. API Response (flatMapLatest в getCharactersUseCase)
	- Загружает персонажей с применёнными фильтрами и пагинацией
	- Результаты сохраняются в Room

6. Storage/Room Fallback (catch блок)
	- Если API ошибка - читаем закэшированные данные из Room

Используемые операторы Flow:
- debounce(300) - отсрочка при частой смене фильтров
- distinctUntilChanged() - исключить повторяющиеся комбинации
- flatMapLatest() - отменить предыдущий API запрос при новой комбинации
- combine() - объединить все 6 источников в одно UI состояние
- catch() - обработка ошибок с fallback к Room
- stateIn() - преобразовать в StateFlow

Ключевые компоненты:
- PreferencesManager - управление preferences через DataStore
- CharacterViewModel - реактивная логика с combine/flatMapLatest/catch
- GetCharactersUseCase - бизнес-логика с фильтрацией и API

---

Используемый API:
Rick and Morty API: https://rickandmortyapi.com/documentation

Endpoints:
1. GET /character?page={page}&name={name}&status={status}&species={species}&type={type}&gender={gender}
2. GET /character/{id}

Что хранится в Room:
1. stored_characters
	- Хранение списка персонажей по последнему выбранному фильтру и страницам
	- Восстановление после перезапуска/оффлайна
	- Открытие detail из Room без API запроса

2. filter_state
	- Хранение последнего выбранного фильтра
	- Текущая страница и totalPages из последнего ответа API

Как проверить (короткий сценарий):
1. Выставить фильтры (например, status=alive, gender=female) и загрузить список
2. Перейти на несколько страниц (или дождаться фоновой докачки)
3. Полностью закрыть приложение
4. Выключить интернет
5. Открыть приложение
6. Восстановился последний фильтр, страница и данные из Room
7. Открыть detail любого уже сохранённого персонажа
8. Detail берёт данные из БД (Room)

Скриншоты:
1. screenshots/List.jpg - экран списка (Grid) с фильтрами
2. screenshots/Loading.jpg - состояние загрузки
3. screenshots/Error.jpg - состояние ошибки
4. screenshots/Detail.jpg - экран detail персонажа
5. screenshots/RestoredAfterRestart.jpg - восстановление состояния после перезапуска
6. screenshots/Room.jpg - состояние Room (filter_state + stored_characters) в Database Inspector
 