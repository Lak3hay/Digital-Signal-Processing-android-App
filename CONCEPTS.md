# CONCEPTS.md

> **Every explanation lives here.** Android, Kotlin, Gradle, and DSP concepts get written into this file rather than scattered across chat replies. Written for someone already comfortable with C/C++/Python/MATLAB â€” so it leans on analogies to those rather than explaining programming itself.
>
> Grown as new concepts come up. Skim the table of contents; read what you need.

**Last updated:** 2026-08-06 â€” seeded with Phase 0 and Phase 1 concepts.

---

## Table of contents

**Toolchain** â€” [Gradle](#gradle) Â· [The SDK, API levels, minSdk](#the-sdk-api-levels-and-minsdk) Â· [adb](#adb) Â· [Debug vs release](#debug-vs-release-builds)
**Kotlin** â€” [vs C++/Python](#kotlin-for-cpython-programmers) Â· [Arrays and numerics](#arrays-and-numerics)
**Android** â€” [Activity lifecycle](#the-activity-lifecycle) Â· [The main thread rule](#the-main-thread-rule) Â· [Coroutines and dispatchers](#coroutines-and-dispatchers)
**Compose** â€” [Declarative UI](#declarative-ui) Â· [Recomposition](#recomposition) Â· [State and hoisting](#state-and-state-hoisting) Â· [Canvas](#canvas-drawing)
**This app's code** â€” [File map](#the-file-map-and-the-order-to-read-it-in) Â· [MainActivity walkthrough](#mainactivitykt-walked-through) Â· [LiveAudioScreen walkthrough](#liveaudioscreenkt-walked-through--the-interesting-one) Â· [Navigation](#navigation-what-this-app-does-and-what-it-doesnt) Â· [State tiers & the missing ViewModel](#state-remember-remembersaveable-and-the-viewmodel-this-app-doesnt-have) Â· [Effects](#effects-which-one-and-when) Â· [Permissions](#runtime-permissions) Â· [Threading](#threading-concretely) Â· [Modifiers](#modifiers) Â· [Resources & manifest](#resources-and-the-manifest) Â· [Gradle files](#the-gradle-files) Â· [What a larger app adds](#what-a-larger-app-would-add-and-why-this-one-doesnt)
**Testing** â€” [Unit vs instrumented](#unit-tests-vs-instrumented-tests)
**DSP conventions** â€” [MATLAB vs textbook](#matlab-vs-textbook-conventions) *(fill in as encountered)*

---

## Toolchain

### Gradle

Gradle is the build system â€” the analogue of `make` or CMake, but it also resolves and downloads dependencies like `pip`.

- `build.gradle.kts` files are the build scripts. There's one at the project root (shared config) and one per module (`app/build.gradle.kts`, where dependencies and SDK versions go).
- `gradlew.bat` is the **Gradle wrapper** â€” a small script that downloads and runs the exact Gradle version the project expects. Always use `.\gradlew.bat`, never a globally installed `gradle`. This is why the project builds identically on any machine.
  - The wrapper is four files: `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar` (the ~46 KB bootstrapper), and `gradle-wrapper.properties` (which Gradle version, from where).
  - `gradle-wrapper.properties` here points at a **local** `file://` distribution rather than the usual HTTPS URL, because GitHub is unreachable from the JVM on this machine. `README.md` Â§4 has the full diagnosis. `distributionSha256Sum` still enforces integrity.
  - The `wrapper` task needs a `settings.gradle.kts` to exist first â€” Gradle refuses to run any task in a directory that isn't already a Gradle build. Chicken-and-egg: write the build files, *then* generate the wrapper.
- The first build is slow (downloading Gradle plus dependencies). Later builds are incremental and fast.
- Gradle caches everything under `GRADLE_USER_HOME` (default `~/.gradle`). **This cache grows to several GB** â€” the reason it's on the radar in this project's disk planning.

### AGP 9 has built-in Kotlin support

Until AGP 8.x, an Android Kotlin project applied two plugins: `com.android.application` **and** `org.jetbrains.kotlin.android`. **From AGP 9.0 onward the Kotlin plugin is built in, and applying it separately is a hard error**, not a warning:

```
The 'org.jetbrains.kotlin.android' plugin is no longer required for Kotlin
support since AGP 9.0.
```

So `app/build.gradle.kts` applies only `com.android.application` plus the Compose compiler plugin (`org.jetbrains.kotlin.plugin.compose`, still separate). Almost every tutorial online predates this and will show the old two-plugin form.

Related: since Kotlin 2.0, Compose needs its own compiler plugin â€” the old `composeOptions { kotlinCompilerExtensionVersion }` block is gone.

### The SDK, API levels, and minSdk

Android versions are identified by **API level** (an integer) more often than by marketing name. API 26 = Android 8.0, API 34 = Android 14.

Three numbers appear in `build.gradle.kts`:

| | Meaning |
|---|---|
| `minSdk` | Oldest Android version the app will install on. Lower = more devices, but fewer APIs available. |
| `targetSdk` | Version the app was tested against. Controls opt-in behavior changes. Set to current. |
| `compileSdk` | Version of the SDK used to compile. Set to current. |

`minSdk` is the one with a real tradeoff. This project sets it from what the test phone actually runs.

### adb

**Android Debug Bridge** â€” the command-line channel to the device.

```powershell
adb devices              # list attached devices
adb logcat -s DspLab     # stream logs, filtered to our tag
adb install app.apk      # install manually
adb shell                # shell on the phone
```

If `adb devices` shows `unauthorized`, the RSA prompt on the phone hasn't been accepted. If the list is empty: USB debugging is off, the cable is charge-only, or the driver is missing.

### Debug vs release builds

Debug builds are signed with an automatic throwaway key, are not optimized, and install over USB â€” that's the whole development loop. Release builds are optimized, shrunk, and need a real signing key. Only relevant at Phase 3 submission.

---

## Kotlin

### Kotlin for C/Python programmers

The parts that differ from what you know:

```kotlin
val x = 5            // immutable â€” like const. Default choice.
var y = 5            // mutable
val z: Double = 5.0  // explicit type; usually inferred

fun dft(x: DoubleArray): DoubleArray { ... }   // return type after the signature

// Null safety â€” enforced by the compiler, not convention
var a: String  = "hi"   // cannot be null, ever
var b: String? = null   // nullable; compiler forces you to handle the null case
b?.length               // safe call â€” evaluates to null if b is null

// Data classes: constructor, equals, hashCode, toString, copy â€” all generated
data class Complex(val re: Double, val im: Double)

// Trailing lambda syntax â€” reads oddly at first, appears constantly in Compose
Column { Text("hi") }   // the braces are an argument to Column(), not a block
```

Two things that trip people up coming from C:

- **No implicit numeric conversion.** `Int` does not silently become `Double`. Write `i.toDouble()`. Annoying for ten minutes, then it prevents a class of bug permanently.
- **Everything is an expression.** `if`, `when` (Kotlin's `switch`) all return values: `val s = if (n > 0) 1 else -1`.

### Arrays and numerics

Use `DoubleArray`, not `Array<Double>`. The former is a primitive `double[]` on the JVM; the latter is an array of boxed objects â€” slower and heavier for DSP work.

```kotlin
val x = DoubleArray(1024)              // zero-filled
val y = DoubleArray(1024) { i -> sin(i.toDouble()) }   // initialized by lambda
x.size                                 // not x.length
```

JVM doubles are IEEE 754 â€” identical to MATLAB's default `double` and C's `double`. This is why bit-level agreement with MATLAB fixtures is a reasonable expectation, not wishful thinking. `Math.PI`, `sin`, `cos` come from `kotlin.math`.

---

## Android

### The Activity lifecycle

An **Activity** is roughly one screen. Unlike a desktop program with `main()` running start to finish, Android calls into your Activity as the user and OS move it around:

```
onCreate â†’ onStart â†’ onResume â†’ [running] â†’ onPause â†’ onStop â†’ onDestroy
```

The consequence that matters: **the OS can destroy and recreate your Activity at any time** â€” screen rotation is the everyday case. Anything held in a plain variable is lost. This is why Android has explicit state-holding mechanisms rather than just globals, and why the DSP core in this project holds no state that matters across recreation.

### The main thread rule

Android has one **main thread** (also called the UI thread). Two hard rules:

1. **Only the main thread may touch the UI.**
2. **Blocking the main thread freezes the app.** Block it for ~5 seconds and Android kills the app with an ANR ("Application Not Responding").

A 4096-point naive DFT is O(NÂ²) â€” roughly 16 million complex operations. **That does not belong on the main thread.** This is the central reason the app uses coroutines.

### Coroutines and dispatchers

Kotlin's answer to "do work off the main thread without callback spaghetti." Closest analogue: Python's `async`/`await`, but with real thread pools underneath.

```kotlin
lifecycleScope.launch {                  // starts on the main thread
    val spectrum = withContext(Dispatchers.Default) {
        fft(signal)                      // runs on a background thread pool
    }
    updateChart(spectrum)                // back on the main thread automatically
}
```

The dispatchers worth knowing:

| Dispatcher | Use for |
|---|---|
| `Dispatchers.Main` | UI updates |
| `Dispatchers.Default` | CPU-bound work â€” **all DSP computation** |
| `Dispatchers.IO` | File and network I/O (many threads, mostly blocked) |

`withContext` switches threads and switches back when the block returns â€” that's what makes the code read sequentially despite being concurrent.

---

## Compose

### Declarative UI

The older Android approach was imperative: build a view tree, hold references, mutate them (`textView.setText(...)`). Compose is declarative, like React: **you write a function that describes what the UI should look like for a given state, and the framework figures out what to change.**

```kotlin
@Composable
fun SpectrumScreen(spectrum: DoubleArray) {
    Column {
        Text("Magnitude spectrum")
        SpectrumPlot(spectrum)
    }
}
```

There is no "update the plot" call anywhere. New data in, the function runs again, the UI matches. Mental shift: *stop thinking about transitions, describe the destination.*

### Recomposition

When state a `@Composable` reads changes, Compose re-runs that function. This is **recomposition**.

Consequences that bite:

- A composable can run **many times per second**, and Compose may skip or reorder calls. **Never do expensive work directly inside a composable** â€” an FFT there would run on every frame, on the main thread. Compute outside; pass results in.
- Composables must be **side-effect free**. No file writes, no global mutation.

### State and state hoisting

```kotlin
var frequency by remember { mutableStateOf(440.0) }
```

- `mutableStateOf` creates state Compose watches. Assigning to it triggers recomposition of whatever reads it.
- `remember` makes the value survive recomposition (without it, it resets every time the function re-runs).
- `rememberSaveable` additionally survives Activity recreation, like rotation.

**State hoisting** is the governing pattern: a composable that owns no state and takes its data plus callbacks as parameters is reusable and testable. Push state up to a common parent; push events down as lambdas.

```kotlin
@Composable
fun FrequencySlider(value: Double, onValueChange: (Double) -> Unit)  // stateless, reusable
```

### Canvas drawing

`Canvas` is the escape hatch to direct 2D drawing â€” where every plot in this app gets rendered.

```kotlin
Canvas(modifier = Modifier.fillMaxWidth().height(200.dp)) {
    // size.width, size.height available here, in pixels
    drawLine(color = Color.Blue, start = Offset(x0, y0), end = Offset(x1, y1))
    drawPath(path, color = Color.Red, style = Stroke(width = 2f))
}
```

Two coordinate facts that matter for plotting:

- **Y grows downward.** Screen y=0 is the top. Every waveform plot needs a flip: `screenY = height * (1 - (value - min) / (max - min))`.
- **`dp` vs pixels.** `dp` (density-independent pixels) keeps physical size consistent across screen densities. Inside `Canvas`, `size` is in raw pixels. Use `dp` for layout, pixels for drawing math.

For a spectrum with more points than pixels, decimate before drawing â€” pushing 4096 line segments into a 1080-pixel-wide canvas wastes time and looks no different.

---

## Reading this app's Android code

Everything above is vocabulary. This section is the working knowledge: how the pieces actually fit together **in this repository**, with the real files named. If you read only one thing here, read the two file walkthroughs.

### The file map, and the order to read it in

| Order | File | Why |
|---|---|---|
| 1 | `MainActivity.kt` | ~170 lines. The entry point, navigation, and the top-level state. |
| 2 | `ui/components/Controls.kt` | The simplest composables in the app. Pure state hoisting, nothing else. |
| 3 | `ui/screens/SignalGeneratorScreen.kt` | The simplest screen: state in, charts out, no effects. |
| 4 | `ui/charts/Charts.kt` | Canvas drawing and coordinate mapping. |
| 5 | `ui/screens/LiveAudioScreen.kt` | The hardest and most instructive: effects, lifecycle, permissions, threading. |
| 6 | `audio/AudioCapture.kt` | Threads and a resource that must be released. |

`dsp/` is not on this list on purpose â€” it contains no Android code at all.

### `MainActivity.kt`, walked through

```kotlin
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { Surface { DspLabApp() } } }
    }
}
```

Four things are happening:

- **`ComponentActivity`**, not `Activity` â€” it is the Compose-aware base class, and it is what makes `setContent`, `rememberLauncherForActivityResult` and `BackHandler` available at all.
- **`onCreate`** is the lifecycle callback from Â§Activity lifecycle above. It runs once per Activity *instance* â€” and a rotation destroys and recreates the instance, so it runs again.
- **`setContent`** is the bridge from the old View world into Compose. Everything inside is declarative; everything outside is not. This app crosses that bridge once and never comes back.
- **`MaterialTheme`** and **`Surface`** supply colours, typography and a background to every descendant through `CompositionLocal` â€” an implicit channel that passes values down the tree without threading them through every function signature. That is why `MaterialTheme.typography.labelMedium` works two hundred lines away in `Controls.kt` with nothing passed in.

Then the app itself:

```kotlin
var selected by rememberSaveable { mutableStateOf<String?>(null) }
val module = selected?.let { runCatching { Module.valueOf(it) }.getOrNull() }
BackHandler(enabled = module != null) { selected = null }
```

- `selected` holds a `String?`, not a `Module?`, because **`rememberSaveable` can only store types Android knows how to put in a `Bundle`** â€” primitives, strings, `Parcelable`. An enum is not one, so the name is stored and `Module.valueOf` converts back. `runCatching { â€¦ }.getOrNull()` guards the case where a saved name no longer matches any enum constant, which is what would happen if a module were renamed between two runs.
- **`BackHandler`** intercepts the system back gesture *only while `enabled` is true*. On the module list it is disabled, so back leaves the app as a user expects. Inside a screen it is enabled and returns to the list. Getting this wrong is one of the most common Android bugs: an app that traps back, or one that dumps you out of the app from three levels deep.

### `LiveAudioScreen.kt`, walked through â€” the interesting one

This one file touches effects, lifecycle, permissions and threading. It is worth reading twice.

**The permission gate** is the outer structure:

```kotlin
var hasPermission by remember { mutableStateOf(hasAudioPermission(context)) }
val launcher = rememberLauncherForActivityResult(
    ActivityResultContracts.RequestPermission()
) { granted -> hasPermission = granted; denied = !granted }
```

`rememberLauncherForActivityResult` registers a callback with the Activity for a result that will arrive later, from a different screen owned by the OS. The `launcher.launch(...)` call shows the system dialog; the lambda runs when the user answers. Note that the *initial* value is read with `hasAudioPermission(context)` rather than assumed false â€” the permission may already have been granted in a previous session.

**The microphone's lifetime** is a `DisposableEffect`:

```kotlin
DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_STOP -> capture.stop()
            Lifecycle.Event.ON_START -> if (!capture.start()) error = capture.lastError
            else -> Unit
        }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    if (!capture.start()) error = capture.lastError
    onDispose {
        lifecycleOwner.lifecycle.removeObserver(observer)
        capture.stop()
    }
}
```

Three separate teardown paths, and all three are necessary:

1. **`onDispose`** runs when the composable leaves the tree â€” navigating back to the module list. Without it the mic would stay open forever.
2. **`ON_STOP`** runs when the app goes to the background while the screen is still composed â€” pressing Home. Without it, the app would hold the microphone while not visible, blocking every other app.
3. **`ON_START`** reopens it on return, because step 2 closed it.

This is not theoretical: when the app was tested, navigating back visibly extinguished the OS microphone indicator. That is `onDispose` firing.

**The analysis loop** is a `LaunchedEffect`:

```kotlin
LaunchedEffect(filterKind, cutoffHz) {
    val taps = /* design the FIR filter once, here */
    while (isActive) {
        val result = withContext(Dispatchers.Default) { /* FFT, filtering */ }
        waveform = result.waveform; /* â€¦ */ frame++
        delay(40)
    }
}
```

The **keys** `(filterKind, cutoffHz)` are the whole design. A `LaunchedEffect` starts a coroutine when it enters the composition and **cancels and restarts it whenever a key changes**. So moving the cutoff slider cancels the running loop and starts a new one that designs a new filter â€” the filter is designed once per parameter change, not once per frame. Had the keys been omitted (`LaunchedEffect(Unit)`), the loop would never see a new cutoff. Had the filter design been inside the `while`, it would run 25 times a second for no reason.

`while (isActive)` is cooperative cancellation: when the coroutine is cancelled, `isActive` goes false and the loop exits rather than running forever against a dead screen.

`withContext(Dispatchers.Default)` moves the FFT off the main thread and back again, and returns a single `AnalysisFrame` object rather than assigning five `var`s from the background â€” assignments to Compose state should happen on the main thread, and returning one value makes that trivially true.

`delay(40)` is a *suspending* delay, not `Thread.sleep`. It releases the thread rather than blocking it.

### Navigation: what this app does, and what it doesn't

This app navigates with a single saveable string and a `when`. That is a deliberate choice, and the reasoning generalises:

- **Flat list of destinations, no arguments to pass, no deep links** â†’ a state variable is enough, and it survives rotation for free with `rememberSaveable`.
- **Arguments, nested graphs, deep links, or a back stack more than one level deep** â†’ use Navigation Compose (`androidx.navigation:navigation-compose`), where you declare a `NavHost` with routes like `"filter/{filterId}"` and navigate by string.

The cost of the simple approach is real but small here: there is no back *stack*, only a back *step*. If this app ever grew a screen that opened another screen, the `String?` would have to become a list, and at that point the library is the better answer.

### State: `remember`, `rememberSaveable`, and the ViewModel this app doesn't have

Three tiers, and this project uses only the first two:

| | Survives recomposition | Survives rotation | Survives process death |
|---|---|---|---|
| plain `var` | âœ— | âœ— | âœ— |
| `remember { mutableStateOf(x) }` | âœ“ | âœ— | âœ— |
| `rememberSaveable { mutableStateOf(x) }` | âœ“ | âœ“ | âœ“ (small data only) |
| `ViewModel` | âœ“ | âœ“ | âœ— (needs `SavedStateHandle`) |

**Why there is no ViewModel here.** A `ViewModel` outlives configuration changes and is the standard home for state that is expensive to rebuild or must survive rotation. This app does not need one because every screen's state is a handful of numbers, and every derived value â€” spectra, filter coefficients â€” is recomputed from them in under a millisecond. Rotating the FIR Designer loses nothing, because re-deriving the filter is instant.

**When you would need one:** state that costs real time or money to obtain. A network response, a database query, a long-running computation. If `FirDesign` took two seconds, throwing that away on every rotation would be unacceptable and the design would move into a `ViewModel`.

Note that `LiveAudioScreen` uses `remember`, not `rememberSaveable`, for its spectra â€” deliberately. Audio data is *stale the moment it is captured*; preserving a spectrum across rotation would restore a picture of a second ago. The right behaviour is to drop it and capture fresh.

### Effects: which one, and when

An **effect** is how a declarative UI does something that isn't drawing â€” start a coroutine, register a listener, open a device.

| Use | When |
|---|---|
| `LaunchedEffect(keys)` | Run suspending work while composed. Cancels and restarts on key change. â†’ the analysis loop |
| `DisposableEffect(keys)` | Anything needing symmetric cleanup. `onDispose` is mandatory. â†’ the microphone |
| `rememberCoroutineScope()` | Launch work from a *callback* (a click), not from composition. â†’ the DFT-vs-FFT race in `FftExplorerScreen` |
| `SideEffect` | Publish state to non-Compose code after each successful composition |

The distinction between the first and third matters: `LaunchedEffect` is tied to *being composed*, so it starts by itself. `rememberCoroutineScope` gives you a scope to launch from *an event*, which is why the race button uses it â€” the work should happen when tapped, not when the screen appears.

**The rule for keys:** a key is anything the effect's work depends on. Too few keys and the effect uses stale values; too many and it restarts constantly. `LaunchedEffect(filterKind, cutoffHz)` names exactly what the loop reads.

### Runtime permissions

Android has two kinds. **Install-time** permissions (internet, vibrate) are granted by declaring them. **Dangerous** permissions â€” microphone, camera, location, contacts â€” must additionally be requested at runtime and can be revoked at any moment.

`RECORD_AUDIO` is dangerous, so this app does three things, all visible in the code:

1. **Declares it** in `AndroidManifest.xml`. Without this the runtime request is rejected silently.
2. **Declares the hardware optional**: `<uses-feature android:name="android.hardware.microphone" android:required="false" />`. Without `required="false"`, Play Store would hide the app from devices with no microphone â€” wrong here, since six of the seven screens don't need one.
3. **Asks at runtime**, with a rationale shown *before* the system dialog. The rationale matters: a dialog that appears with no explanation gets denied.

The state to handle, and this app handles all three: never asked, granted, and denied. The denied branch points at Settings, because after a denial the system dialog may not appear again.

### Threading, concretely

The main thread rule from Â§The main thread rule, applied:

| Work | Where it runs | Why |
|---|---|---|
| Drawing, state assignment | main | Required |
| 2048-point FFT, FIR filtering | `Dispatchers.Default` | ~25Ã—/second; would visibly stutter the UI |
| `AudioRecord.read` | a dedicated `Thread` | Blocks until its buffer fills. Not a coroutine â€” a blocking read would occupy a dispatcher thread indefinitely |
| Naive DFT race | `Dispatchers.Default` | ~4M complex ops; would freeze the UI outright |

**Why the audio thread is a raw `Thread` and not a coroutine** is worth understanding. `Dispatchers.IO` exists for blocking work, but audio capture must also run at `THREAD_PRIORITY_URGENT_AUDIO` and run uninterrupted for the app's lifetime. A dedicated thread expresses that directly. Coroutines are for structured, cancellable, short-lived work; this is neither.

The handoff between them is `RingBuffer` â€” one producer, one consumer, `@Synchronized`. See its class comment for why a lock beat a lock-free design here.

### Modifiers

`Modifier` is a chain, and **order is significant**:

```kotlin
Modifier.fillMaxWidth().background(Color.Red).padding(12.dp)  // padding INSIDE the red
Modifier.fillMaxWidth().padding(12.dp).background(Color.Red)  // padding OUTSIDE the red
```

Each call wraps the previous one, so modifiers apply outside-in. The mental model that works: read the chain left to right as "take the available space, thenâ€¦". `Modifier.fillMaxSize().statusBarsPadding()` in `MainActivity` means *fill the screen, then inset by the status bar height* â€” which is why content does not slide under the clock.

### Resources and the manifest

`res/values/strings.xml` holds user-visible text. The reason is localisation: adding `res/values-hi/strings.xml` gives a Hindi build with no code change. This app only half-follows the rule â€” `app_name` is a resource, but screen text is hardcoded in Kotlin. That is a deliberate trade for a single-language course project, and it is the first thing that would have to change to ship more widely.

`res/values/themes.xml` defines the *Activity window* theme, which is separate from `MaterialTheme`. It controls what the OS draws before Compose starts â€” which is why it is `NoActionBar`, so no legacy title bar appears above the Compose UI.

`AndroidManifest.xml` is what the OS reads *before* running any code: which Activity to launch, what permissions are wanted, what hardware is needed. The `<intent-filter>` with `MAIN` + `LAUNCHER` is precisely what puts an icon in the app drawer â€” remove it and the app installs but cannot be launched.

### The Gradle files

Three files, three jobs:

- **`gradle/libs.versions.toml`** â€” the *version catalog*. Every dependency version in one place, referenced elsewhere as `libs.androidx.activity.compose`. Without it, versions scatter across build files and drift apart.
- **`app/build.gradle.kts`** â€” the module build. `android { }` configures the SDK versions and build types; `dependencies { }` lists libraries. Note `testImplementation(libs.gson)`: a **test-only** dependency, so Gson is used to read MATLAB fixtures but never ships in the APK.
- **`build.gradle.kts` (root)** â€” declares plugins with `apply false`, making versions available to modules without applying them at the root.

The `platform(libs.androidx.compose.bom)` line is worth understanding: a **BOM** (bill of materials) fixes the versions of a whole family of libraries at once, so the individual Compose artifacts need no version at all and cannot drift into an incompatible mix.

### What a larger app would add, and why this one doesn't

Honest scoping â€” everything below is standard practice and deliberately absent here:

| Missing | Would be needed when |
|---|---|
| `ViewModel` | State expensive to rebuild, or that must survive rotation |
| Navigation Compose | More than a flat list of screens, or arguments between them |
| Repository layer | Data from more than one source (network, disk, cache) |
| Dependency injection (Hilt) | Enough objects that constructing them by hand becomes the bug |
| `Flow` / `StateFlow` | Streams of data over time; would suit the audio pipeline better than the polling loop here |
| Room | Anything to persist |
| Instrumented tests | Behaviour only reproducible on a device |

The audio pipeline is the clearest candidate for improvement: it currently **polls** every 40 ms. A `Flow` that emits when a block is ready would be more idiomatic and would eliminate the fixed delay.

### A wart in this codebase, left visible on purpose

`MainActivity.kt` ends its detail branch with:

```kotlin
Column(modifier = Modifier.padding(24.dp)) { }
```

An empty `Column` used purely to add space at the bottom of a scrolling screen. The idiomatic form is `Spacer(Modifier.height(24.dp))`, which says what it means and allocates no layout node for children that do not exist. It works, so it survived â€” worth knowing both that it is a smell and that recognising the difference is most of what "reads like idiomatic Compose" means.

## Testing

### Unit tests vs instrumented tests

| | Unit tests (`src/test/`) | Instrumented (`src/androidTest/`) |
|---|---|---|
| Runs on | Your PC's JVM | A real phone or emulator |
| Speed | Milliseconds | Tens of seconds |
| Can use `android.*` | No | Yes |
| Command | `.\gradlew.bat test` | `.\gradlew.bat connectedAndroidTest` |

**This distinction is why the `dsp/` package forbids Android imports.** Pure Kotlin means every DSP kernel is exercised by fast JVM unit tests â€” no device, no deployment, sub-second feedback. That speed is what makes it realistic to test every kernel properly instead of eyeballing a plot.

MATLAB fixtures load from `src/test/resources/fixtures/`, readable with ordinary JVM file I/O precisely because no Android runtime is involved.

---

## DSP conventions

### MATLAB vs textbook conventions

The traps below are the **first suspects when a fixture comparison fails** â€” check the convention before debugging the arithmetic. Each gets confirmed and expanded here as it's actually encountered.

**Why the sign of the exponent is the hardest thing to test.** Measured, not theorised â€” from the DFT mutation run on 2026-08-06.

Flipping the exponent sign in both the forward and inverse transform (computing the IDFT and calling it the DFT) was caught by **exactly 1 of 12 tests**. These all missed it:

| Test | Why it missed |
|---|---|
| Round-trip DFTâ†’IDFT | Both transforms flipped, so the pair stays self-consistent and inverts perfectly |
| Parseval energy | Depends only on \|X[k]\|, which is sign-independent |
| Pure-bin magnitude | Same â€” magnitudes are bit-identical under conjugation |
| Conjugate symmetry | Still holds, just mirrored |
| Impulse at n=0 â†’ all ones | X[k]=1 for all k; e^{+j0} = e^{-j0} |
| DC â†’ [N,0,0,0] | Real-valued result, no imaginary part to get wrong |
| Linearity | A property of any linear transform, wrong sign or not |

The one that caught it: **the DFT of `[0,1,0,0]` must be `[1, -j, -1, +j]`**, hand-derived. Only a test asserting a *signed imaginary part* at a *specific bin* against a value computed on paper can distinguish the transform from its inverse.

The practical consequence: with that bug, every magnitude spectrum in the app would look perfectly correct, and only the phase would be silently conjugated. Magnitude plots cannot catch it. This is the concrete reason DEVELOPMENT.md insists on the hand-computable case rather than "the plot looks right."

**A permutation bug hides from every energy and symmetry check.** Second mutation result, from the FFT on 2026-08-07.

Deleting the bit-reversal step from the DIT FFT â€” a real and common bug â€” was caught by only 6 of 16 tests. What missed it, and why:

| Test | Why it missed |
|---|---|
| Parseval energy | Bit-reversal is a **permutation**; shuffling bins conserves energy exactly |
| Impulse at n=0 â†’ all ones | The correct answer is all ones, and any permutation of all-ones is all-ones |
| Constant â†’ impulse at k=0 | Bin 0 maps to itself under bit-reversal |
| 2-point FFT | Bit-reversal at N=2 *is* the identity |
| Single sample | N=1, nothing to permute |

Everything that caught it was a **cross-implementation comparison** â€” DIT vs naive DFT, DIF vs DIT, the error-vs-N sweep. That is the concrete payoff for writing the slow O(NÂ²) DFT first: it is the only thing that can detect an output permutation.

General lesson across both mutations: **invariants (energy, symmetry, linearity) are weak detectors.** They hold for whole families of wrong answers. Only a value compared against an independently-derived one â€” by hand or by another implementation â€” pins the answer down.

**Why the FFT is more accurate than the naive DFT.** Counter-intuitive but measured: at N=1024 against MATLAB, the radix-2 FFT had relative error 2.6e-16 against the naive DFT's 6.0e-16. The FFT accumulates rounding through logâ‚‚(N)=10 butterfly stages; the naive DFT sums N=1024 products into each bin, so its error grows roughly with N rather than log N. The fast algorithm is the numerically better one â€” it is not a speed-for-accuracy trade.

**Goertzel: the phase factor that is invisible on-bin.** Found by a failing test on 2026-08-07.

The Goertzel resonator has transfer function $H(z) = \frac{1 - e^{-j\omega}z^{-1}}{1 - 2\cos(\omega)z^{-1} + z^{-2}} = \frac{1}{1 - e^{j\omega}z^{-1}}$, so its impulse response is $h[n] = e^{j\omega n}$. Convolution therefore leaves a leading phase factor:

$$y[N] = \sum_{m=0}^{N-1} x[m]\,e^{j\omega(N-m)} = e^{j\omega N} X(\omega)$$

**That factor is unity only when $\omega N$ is a multiple of $2\pi$ â€” i.e. only exactly on a DFT bin.** So an implementation that omits the correction is exactly right at every integer bin and quietly wrong everywhere else. Worse, $|e^{j\omega N}| = 1$, so **magnitude is unaffected** and any detector looking only at $|X|$ â€” including the DTMF test here â€” passes regardless.

Seven integer-bin tests passed against the broken version. Only the off-bin test, comparing the *complex* value against a direct sum at that exact frequency, caught it. Same lesson as the DFT sign flip: magnitudes hide phase errors.

Two further gotchas:

- **Evaluate at n = N, not n = Nâˆ’1.** The recurrence must run one step past the data with a zero input. Stopping early leaves the answer short by $e^{+j2\pi k/N}$ â€” which is *also* unity at k=0, so the error again survives casual testing. Hand-checked: x=[0,1,0,0], k=1, N=4 gives âˆ’1 instead of âˆ’j.
- **MATLAB's `goertzel` is 1-based:** `goertzel(x, k+1)` corresponds to `fft` bin `k`.

**Goertzel degrades at large N â€” it is not a general FFT substitute.** Its poles sit exactly *on* the unit circle, making the recurrence marginally stable, so rounding accumulates instead of decaying. Measured in MATLAB's own implementation against `fft`:

| N | 8 | 64 | 512 | 4096 | 32768 |
|---|---|---|---|---|---|
| rel. error | 2.7e-15 | 2.7e-14 | 3.2e-13 | 3.2e-11 | 1.9e-9 |

Our implementation tracks this closely (1.6e-13 absolute at N=64 against MATLAB's 4.7e-13). This is a property of the algorithm, not a bug â€” but it means Goertzel belongs on short blocks (DTMF uses N=205) and the FFT belongs everywhere else. Contrast the FFT, whose error *falls* relative to the naive DFT as N grows.

**DFT scaling.** MATLAB's `fft` applies **no** normalization; `ifft` applies `1/N`:

$$X[k] = \sum_{n=0}^{N-1} x[n]\, e^{-j2\pi kn/N} \qquad x[n] = \frac{1}{N}\sum_{k=0}^{N-1} X[k]\, e^{+j2\pi kn/N}$$

Other conventions split the factor as $1/\sqrt{N}$ on both sides. Proakis matches MATLAB. **The Kotlin implementation follows MATLAB/Proakis**, so fixtures compare directly with no scaling fudge. A uniform factor-of-N discrepancy always means this, never a bug in the butterfly.

**Confirmed against MATLAB 2026-08-07**, not merely assumed. The fixture `exp(+j2Ï€kâ‚€n/N)` with kâ‚€=5, N=32 gives a peak at **bin 5** of magnitude **exactly 32.0**. Two conventions fall out of that one number: the peak at bin 5 rather than 27 fixes the exponent sign, and the magnitude of 32 rather than 1 fixes the absence of forward scaling. Agreement across all four DFT fixtures is at relative error â‰¤ 1.05e-15.

Each fixture carries its declared convention in its own config block, and the test asserts that string before using the data â€” so a fixture regenerated some day under a different convention fails loudly instead of quietly shifting the reference.

**Frequency normalization in `fir1`.** MATLAB's `fir1(n, Wn)` takes `Wn` normalized so that **`1.0` = Nyquist = fs/2**. So a 1 kHz cutoff at fs = 8 kHz is `Wn = 0.25`, not `0.125`. Three plausible conventions collide here â€” Hz, rad/sample (`Ï‰ = 2Ï€f/fs`, Nyquist at Ï€), and MATLAB's normalized form. A cutoff off by exactly 2Ã— is this.

Confirmed against R2025a on 2026-08-07 by measuring where the half-gain point actually falls: |H| at Ï‰ = WnÂ·Ï€ is 0.51 (the âˆ’6 dB point), while at Ï‰ = WnÂ·2Ï€ it is 0.014, deep in the stopband. The API therefore names the parameter `cutoffNormalized` and offers `lowpassHz(order, cutoffHz, sampleRateHz, â€¦)` for callers who would rather not convert.

**`fir1` also scales by default, and the reference point depends on the filter type.** This is a second trap sitting behind the first: a design can have exactly the right shape and still be wrong by a constant factor.

| Type | Ideal h[n] before windowing | Normalized to unit gain at |
|---|---|---|
| Lowpass | `WnÂ·sinc(Wn(nâˆ’M))` | DC â€” `sum(b) = 1` |
| Highpass | `Î´[nâˆ’M] âˆ’ lowpass` | Nyquist â€” `sum(b[n]Â·(âˆ’1)â¿) = 1` |
| Bandpass | `W2Â·sinc(W2(nâˆ’M)) âˆ’ W1Â·sinc(W1(nâˆ’M))` | band centre |
| Bandstop | `Î´[nâˆ’M] âˆ’ bandpass` | DC |

`fir1(â€¦, 'noscale')` gives the raw windowed sinc. Both variants are fixtured here, because matching only one leaves the other free to be wrong.

Other `fir1` facts established by measurement: order N yields **N+1 taps**; the default window is **Hamming symmetric** (matches to 0.000e+00, while periodic differs by 2.4e-2); coefficients are symmetric to exactly 0.0.

**Type II filters cannot be highpass.** An even-length symmetric FIR (odd order, b[n] = b[Lâˆ’1âˆ’n]) has a **forced zero at Nyquist** â€” the alternating sum giving the Nyquist gain cancels in pairs identically. So highpass and bandstop, which must pass Nyquist, require an *even* order.

MATLAB handles this by silently incrementing the order and issuing a warning. **This project refuses instead**, with an error naming the reason. Quietly returning a filter of different length than requested is worse than explaining why the request is impossible â€” and in a teaching app the error message is itself the lesson. A deliberate, documented divergence from `fir1`.

**Frequency sampling: the half-integer group delay trap.** Found by a failing test on 2026-08-07.

Frequency sampling imposes a linear-phase ramp `H[k] = A[k]Â·e^{âˆ’j2Ï€kM/N}` with group delay M = (Nâˆ’1)/2, then inverse-transforms. For **odd** N, M is an integer, `e^{âˆ’j2Ï€M} = 1`, the spectrum is conjugate-symmetric and h comes out real.

For **even** N, M is a half-integer and `e^{âˆ’j2Ï€M} = âˆ’1`, so

$$H[N-k] = -\overline{H[k]}$$

The spectrum is *anti*-conjugate-symmetric, the inverse transform is imaginary, and taking `.re` silently returns approximately zero. The symptom was a designed filter whose response at the sample points was ~1e-16 instead of 1.

The fix is to apply the ramp only up to Nyquist and mirror the upper half by explicit conjugation, forcing a real result by construction. Even-length designs additionally require |H[N/2]| = 0, which is the same Type II constraint as above.

**IIR: prewarping, and why it matters more near Nyquist.** The bilinear transform maps the whole analog frequency axis onto the finite digital one, so it necessarily *warps* frequency:

$$\Omega = \frac{2}{T}\tan\!\left(\frac{\omega}{2}\right)$$

Designing an analog filter at the naive cutoff and transforming it therefore lands the digital cutoff somewhere else. Prewarping means deliberately designing the analog filter at Î© = (2/T)Â·tan(Ï‰/2) so that the warp carries it to the intended Ï‰. MATLAB's `butter` does this internally; reproducing `butter` from `buttap` + `bilinear` requires it and matches to 4.1e-15.

How much it matters, measured:

| Wn | naive WnÂ·Ï€ | prewarped 2Â·tan(WnÏ€/2) | ratio |
|---|---|---|---|
| 0.1 | 0.314 | 0.317 | 1.008 |
| 0.5 | 1.571 | 2.000 | 1.273 |
| 0.8 | 2.513 | 6.155 | **2.449** |

Negligible for low cutoffs â€” which is exactly why an implementation missing it can seem to work â€” and a factor of 2.4 near Nyquist. Against the MATLAB fixture at Wn=0.5 the prewarped design errs by 1.1e-16 and the un-prewarped by 9.0e-01.

**Butterworth prototype poles** lie *on* the unit circle in the s-plane at Î¸â‚– = Ï€(2k+nâˆ’1)/(2n), k = 1â€¦n â€” equally spaced, always in the left half-plane, never on the imaginary axis. H(s) = 1/âˆ(sâˆ’pâ‚–). Confirmed against `buttap`.

**Impulse invariance uses the T-scaled convention** in MATLAB: h[n] = TÂ·hâ‚(nT), so

$$H(z) = \sum_i \frac{T\,r_i}{1 - e^{p_i T}z^{-1}}$$

Verified to 1.4e-17 on a first-order case where hâ‚(t) = e^{âˆ’Î±t} has a closed form. Dropping the T gives a filter whose gain is off by the sample rate â€” a factor of 10 or 8000 depending on fs, not a subtle error, but one that a normalised magnitude plot would hide entirely.

**The two methods differ fundamentally**, and it is worth knowing which to reach for:

| | Bilinear | Impulse invariance |
|---|---|---|
| Frequency axis | warped (needs prewarping) | linear, but **aliased** |
| Preserves | magnitude shape | impulse response shape |
| Highpass | fine | unusable â€” the analog response never decays, so aliasing dominates |

`fir1`-style representation note: MATLAB's `impinvar` pads the numerator with a **trailing zero** so b and a share a length of order+1, even though the partial-fraction numerator has degree orderâˆ’1. The values are unaffected; matching the padding keeps fixture comparisons literal.

**Factoring is a one-way street: keep the zeros and poles.** Expanding zeros and poles into (b, a) coefficients is exact. Recovering them afterwards by root-finding is not â€” and with *repeated* roots it is catastrophically bad, because a multiplicity-m root can only be located to roughly Îµ^(1/m). At double precision that is about 1e-2 for m=8.

A Butterworth lowpass numerator is exactly (1+zâ»Â¹)â¿, an n-fold zero at z=âˆ’1. Root-finding it at order 8 returned a scattered cluster (âˆ’0.999973 + 0.000087j) rather than a clean 8-fold root, which broke conjugate pairing outright and drifted the cascade's DC gain to 1.0002.

The designer knows the zeros and poles exactly, so `Zpk` carries them forward and `toSecondOrderSections` takes that rather than coefficients. Cascade-versus-direct-form agreement went from a hard failure to **1.5e-14 at order 8**. The general rule: when a value is available exactly at the point of construction, never recover it later by a numerical method.

**Multirate: why the filters are not optional.** `downsample` and `upsample` are pure index operations, and on their own both are wrong:

| Operation | Failure without its filter | Measured |
|---|---|---|
| Downsample by 2 | Everything above the new Nyquist **folds** into band | 3 kHz tone at fs=8000 reappears at 1 kHz, indistinguishable from a real one |
| Upsample by 2 | Zero-stuffing leaves spectral **images** at multiples of the old rate | image at fsâˆ’fâ‚€ = 7 kHz carries **exactly 0.5** of the total energy |

With the filters: the 3 kHz tone's rms drops from 0.7071 to 0.00323, and the image energy fraction falls from 0.5 to 7e-6.

Two details that are easy to miss:
- **Interpolation needs a gain of I.** Zero-stuffing divides average power by the factor, so the anti-image filter must multiply by I or the output is correct in shape but quieter by 1/I.
- **Rational I/D uses one filter, not two.** Interpolate first (never discard information before raising the rate), then a single lowpass at the tighter of the two cutoffs serves as both anti-image and anti-alias. That is the cascade equivalence from the syllabus.

**Group delay is real and must be accounted for.** A linear-phase FIR of order M delays by exactly M/2 samples. Interpolate-then-decimate applies two of them at the upsampled rate, giving M/2 output samples of delay â€” measured at 50, predicted 50. A round-trip test that compares unaligned samples will fail by the full signal amplitude and look like a correctness bug.

**Window symmetry.** Most window functions have two definitions: **symmetric** (`hamming(N)`, for filter design) and **periodic** (`hamming(N,'periodic')`, for spectral analysis). They differ only by whether the divisor is `N-1` or `N` â€” a small difference producing a small, easily-rationalised error, which is exactly what makes it dangerous.

Confirmed against MATLAB R2025a on 2026-08-07:

$$w[n] = a_0 - a_1\cos\!\left(\frac{2\pi n}{D}\right) + a_2\cos\!\left(\frac{4\pi n}{D}\right), \qquad D = \begin{cases} N-1 & \text{symmetric} \\ N & \text{periodic}\end{cases}$$

| Window | aâ‚€ | aâ‚ | aâ‚‚ |
|---|---|---|---|
| Hann | 0.5 | 0.5 | 0 |
| Hamming | 0.54 | 0.46 | 0 |
| Blackman | 0.42 | 0.5 | 0.08 |

Facts established by measurement rather than assumption:

- **`periodic(N)` is exactly the first N samples of `symmetric(N+1)`** â€” difference 0.00e+00, not merely small. That falls straight out of the divisor: `symmetric(N+1)` divides by `N` too.
- **`hann(1) = hamming(1) = blackman(1) = 1`.** The symmetric divisor `N-1` is zero at N=1; MATLAB special-cases it, and so must we, or a NaN silently propagates into a spectrum.
- **MATLAB's `blackman` uses the rounded 0.42 / 0.5 / 0.08**, not the "exact" 7938/18608, 9240/18608, 1430/18608. Those differ by **9.7e-3** â€” far too large to be mistaken for rounding, so it is worth asserting.
- Hamming's endpoints are **0.08, not zero** â€” the defining visible difference from Hann.

**API consequence:** `Windows` takes the symmetry as a *required* argument with no default. A default is precisely how an assumption gets made silently, so the compiler forces the choice at every call site.

**The test that gives the MATLAB comparison teeth** is a negative control: for every fixture, the *opposite* convention is also computed and asserted to fail. Without it, "matches MATLAB" would not establish which definition was implemented. 12 of the 16 fixtures discriminate (the rectangular ones legitimately cannot, since it has no divisor).

**Why windows exist, measured:** for a tone sitting at bin 40.5 with N=256, far-sidelobe energy under a rectangular window is 3.27e+02 versus 1.64e-03 under Hann â€” a factor of roughly **199,000**.

*(Further entries added as encountered.)*
