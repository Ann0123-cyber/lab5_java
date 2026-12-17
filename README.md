# Лабораторна робота №5. Взаємодія Java 25 і Kotlin

Двошаровий JVM-модуль, у якому Java і Kotlin працюють разом в одному Gradle-проєкті:

- **Java** відповідає за дані: незмінні records і репозиторій товарів, що імітує блокуюче введення-виведення;
- **Kotlin** відповідає за логіку: сервіс `ProductCatalogOptimizer` паралельно отримує ціни за допомогою корутин на віртуальних потоках;
- **`HybridApp`** – Java-клієнт, який викликає Kotlin-сервіс як звичайний Java-клас.

## Розрахунок варіанта

- Номер у списку: `N = 17`
- Формула: `V = N mod 3 = 17 mod 3 = 2`
- **Варіант 2: «Оптимізатор динамічного каталогу та цінових стратегій»** (`ProductCatalogOptimizer`)

## Структура

```
src/main/java/ua/kpi/comsys/polyglot/java/
├── package-info.java                @NullMarked для всього пакета
├── ProductBatchQuery.java           record: запит на оцінку партії товарів
├── PricingSummary.java              record: результат оцінки
└── JavaProductRepository.java       репозиторій: 10 товарів, затримка 150–250 мс
src/main/kotlin/ua/kpi/comsys/polyglot/kotlin/
├── ProductRepositoryExtensions.kt   extension-функція storeHeader
└── ProductCatalogOptimizer.kt       сервіс на корутинах і фасад для Java
src/main/java/ua/kpi/comsys/java/
└── HybridApp.java                   Java-клієнт (mainClass)
src/test/java/ua/kpi/comsys/polyglot/
├── CatalogOptimizerJavaApiTest.java виклики Kotlin-коду з Java
└── ProductRecordsTest.java          перевірки records
src/test/kotlin/ua/kpi/comsys/polyglot/
├── JavaProductRepositoryTest.kt     ціни, null, затримка, переривання
└── ProductCatalogOptimizerTest.kt   суми, паралельність, віртуальні потоки, close()
```

## Null-safety на кордоні мов

Пакет `ua.kpi.comsys.polyglot.java` позначено анотацією JSpecify `@NullMarked`, тому всі його типи за замовчуванням non-null. Єдиний виняток – результат `findBasePrice`, позначений `@Nullable`: для невідомого товару метод повертає `null`.

У `build.gradle.kts` явно ввімкнено строгий режим: `-Xjspecify-annotations=strict`. Завдяки цьому Kotlin бачить точні типи замість платформних (`BigDecimal!`), а порушення є помилками компіляції, а не попередженнями:

| Java | Kotlin |
|---|---|
| `@Nullable BigDecimal findBasePrice(long)` | `BigDecimal?` |
| `String getStoreLocation()` | `String` |
| `List<Long> productIds()` | список без `null`-елементів |
| `BigDecimal totalCatalogValue()` | `BigDecimal` |

`null` обробляється оператором Елвіса:

```kotlin
repository.findBasePrice(id) ?: defaultPrice
```

**Перевірка.** Якщо прибрати `?: defaultPrice` і записати результат у змінну non-null типу

```kotlin
val p: BigDecimal = repository.findBasePrice(id)
```

то `./gradlew compileKotlin` завершується помилкою:

```
> Task :compileKotlin FAILED
e: src/main/kotlin/ua/kpi/comsys/polyglot/kotlin/ProductCatalogOptimizer.kt:42:52 Initializer type mismatch: expected 'BigDecimal', actual 'BigDecimal?'.
```

(шлях до файлу скорочено до відносного). Отже, забути про `null` з Java неможливо: такий код не компілюється.

## Корутини на віртуальних потоках

`LoomDispatcher` – це `Executors.newVirtualThreadPerTaskExecutor()`, перетворений на диспетчер корутин. Назва у PascalCase взята зі специфікації: Kotlin conventions допускають такий стиль для властивостей, що посилаються на об'єкти-одинаки, а диспетчери (`Dispatchers.IO`) традиційно називають саме так.

Як працює `calculateBatchValue`:

1. `coroutineScope` створює область, яка завершується лише після всіх дочірніх корутин; помилка в одній скасовує решту.
2. Для кожного id `async(LoomDispatcher)` запускає окрему корутину у власному віртуальному потоці. `Thread.sleep` у репозиторії блокує лише віртуальний потік, а потік-носій звільняється для інших задач.
3. `awaitAll()` чекає на всі ціни, після чого вони додаються через `fold`.

Тому 10 запитів по 150–250 мс виконуються приблизно за час найдовшого з них, а не за 1,5–2,5 с.

Сервіс володіє власним executor-ом і `CoroutineScope`, тому реалізує `AutoCloseable`. `close()` скасовує обчислення, запущені через `calculateBatchValueAsync`, і зупиняє executor; запити, що вже заблоковані у `Thread.sleep`, не перериваються, а завершуються самі. Повторний виклик безпечний. Після `close()` нові виклики не зависають: `calculateBatchValueAsync` повертає future, `join()` якого кидає `CancellationException`.

## ABI, зручний для Java

| Засіб Kotlin | Що отримує Java |
|---|---|
| `@JvmOverloads` | два перевантаження `calculateBatchValueAsync`: з `defaultPrice` і без нього (тоді `BigDecimal.TEN`) |
| `@JvmStatic` | `ProductCatalogOptimizer.create(repo)` без `.Companion` |
| `@Throws` | `throws IllegalArgumentException` у сигнатурі методу |
| `const val` | константа `ProductCatalogOptimizer.DEFAULT_CATEGORY` |
| extension-функція | статичний метод `ProductRepositoryExtensionsKt.storeHeader(repo)` |
| `CompletableFuture` | результат без `Continuation`, який видно в сигнатурі suspend-функції |

Аргументи фасаду перевіряються до запуску корутини, тому `IllegalArgumentException` (від'ємна ціна або `null` у списку) вилітає одразу з виклику, а не з `join()`.

```
$ javap -p build/classes/kotlin/main/ua/kpi/comsys/polyglot/kotlin/ProductCatalogOptimizer.class
Compiled from "ProductCatalogOptimizer.kt"
public final class ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer implements java.lang.AutoCloseable {
  private final ua.kpi.comsys.polyglot.java.JavaProductRepository repository;
  private final kotlinx.coroutines.ExecutorCoroutineDispatcher LoomDispatcher;
  private final kotlinx.coroutines.CoroutineScope scope;
  public static final ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer$Companion Companion;
  public static final java.lang.String DEFAULT_CATEGORY;
  public ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer(ua.kpi.comsys.polyglot.java.JavaProductRepository);
  public final java.lang.Object calculateBatchValue(ua.kpi.comsys.polyglot.java.ProductBatchQuery, java.math.BigDecimal, kotlin.coroutines.Continuation<? super ua.kpi.comsys.polyglot.java.PricingSummary>);
  public final java.util.concurrent.CompletableFuture<ua.kpi.comsys.polyglot.java.PricingSummary> calculateBatchValueAsync(java.util.List<java.lang.Long>, java.math.BigDecimal) throws java.lang.IllegalArgumentException;
  public static java.util.concurrent.CompletableFuture calculateBatchValueAsync$default(ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer, java.util.List, java.math.BigDecimal, int, java.lang.Object) throws java.lang.IllegalArgumentException;
  public void close();
  public final java.util.concurrent.CompletableFuture<ua.kpi.comsys.polyglot.java.PricingSummary> calculateBatchValueAsync(java.util.List<java.lang.Long>) throws java.lang.IllegalArgumentException;
  public static final ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer create(ua.kpi.comsys.polyglot.java.JavaProductRepository);
  public static final kotlinx.coroutines.ExecutorCoroutineDispatcher access$getLoomDispatcher$p(ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer);
  public static final ua.kpi.comsys.polyglot.java.JavaProductRepository access$getRepository$p(ua.kpi.comsys.polyglot.kotlin.ProductCatalogOptimizer);
  static {};
}

$ javap -p build/classes/kotlin/main/ua/kpi/comsys/polyglot/kotlin/ProductRepositoryExtensionsKt.class
Compiled from "ProductRepositoryExtensions.kt"
public final class ua.kpi.comsys.polyglot.kotlin.ProductRepositoryExtensionsKt {
  public static final java.lang.String storeHeader(ua.kpi.comsys.polyglot.java.JavaProductRepository);
}
```

## Версія байткоду

Java- і Kotlin-класи скомпільовано в байткод Java 25 (`major version: 69`):

```
$ javap -v build/classes/kotlin/main/ua/kpi/comsys/polyglot/kotlin/*.class | grep "major version"
  major version: 69
  major version: 69
  major version: 69
  major version: 69
  major version: 69
  major version: 69

$ javap -v build/classes/java/main/ua/kpi/comsys/java/HybridApp.class | grep "major version"
  major version: 69
```

## Приклад виводу `./gradlew run`

```
=== Java 25 - Kotlin Polyglot Interop Application ===
Extension Result: << STORE: KPI-COMSYS-MAIN >>
Processed result; PricingSummary[processedCount=6, totalCatalogValue=670.54, categories=[ALL]]
Result with explicit default price: PricingSummary[processedCount=2, totalCatalogValue=224.99, categories=[ALL]]
Rejected request: defaultPrice must not be negative
```

Перший результат: `199.99 + 49.50 + 15.25 + 320.00 + 75.80 = 660.54` за п'ять відомих товарів плюс стандартні `10` за невідомий товар `404`.

## Запуск

```
./gradlew build
./gradlew test
./gradlew run
```

У Windows замість `./gradlew` використовується `gradlew.bat`. Потрібен JDK 25; якщо його немає, Gradle завантажить його сам через toolchain (плагін foojay-resolver). Для запуску самого Gradle достатньо JDK 17 або новішого.

## Відхилення від специфікації у PDF

- **`package` у `PricingSummary`.** У PDF рядок пропущено, без нього клас потрапив би в пакет за замовчуванням. Також додано перевірки компонентів у конструкторі.
- **`List.copyOf` у records.** Без копії record зберігав би посилання на чужий змінюваний список і не був би справді незмінним.
- **`AutoCloseable` у `ProductCatalogOptimizer`.** Сервіс створює executor і scope, тому має їх звільняти; з Java це зручно робити через try-with-resources.
- **`DEFAULT_CATEGORY = "ALL"`.** Фасад не приймає категорію, а `ProductBatchQuery` її вимагає, тому використовується іменована константа.
- **`kotlinx-coroutines-jdk8`.** Артефакт підключено в тій самій версії, що й `core`, як вимагає завдання. Фактично він порожній: міст `kotlinx.coroutines.future` уже входить до `kotlinx-coroutines-core`.
- **Версія foojay-resolver** вказана в `settings.gradle.kts`, а не у Version Catalog, бо блок `plugins` у settings виконується до створення каталогу.
