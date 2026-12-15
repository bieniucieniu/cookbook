# Agent instructions

Monorepo: Gradle (Kotlin JVM + KMP) + pnpm (JS). Micronaut API at `apps/api`; JS apps under `apps/`.

```
apps/
  api       Micronaut (JVM, Netty)    Gradle `:apps:api`
  web       Solid 2 start mode (SSR)  Vite+  pnpm `web`
  mobile    KMP + Compose MP app      Gradle `:apps:mobile:shared`, `:apps:mobile:androidApp`; Xcode `iosApp`
packages/
  api-client Generated cookbook API client (KMP, Ktor)  Gradle `:packages:api-client`
  workos    WorkOS client (JVM, Micronaut HTTP client + Serde)  Gradle `:packages:workos`
  storybook Solid Storybook          scans the monorepo  pnpm `@cookbook/storybook`
```

New JS app → `apps/<name>`. API stays `apps/api`. New shared lib → `packages/<name>`.

## Tooling

Use [devenv](https://devenv.sh). `devenv shell` or `direnv allow`.

| Tool                                                   | Source       | Do not use                                    |
| ------------------------------------------------------ | ------------ | --------------------------------------------- |
| JDK 25, Gradle 9, Node, pnpm 11, Postgres, Xcode clang | `devenv.nix` | `./gradlew`, Corepack, `packageManager` field |

Kotlin/Native (the iOS side of the mobile app) links with Xcode `clang`. devenv uses `stdenvNoCC`, so no Nix C toolchain is on `PATH`. It still unsets `DEVELOPER_DIR` and `SDKROOT` (the Nix Apple SDK hook sets them) so `xcrun` resolves Xcode.

Postgres: `devenv up` (or a profile that starts it). URL `postgresql://127.0.0.1:5432/cookbook`, user/password `cookbook`.

Server config: env vars, mapped to properties in `apps/api/src/main/resources/application.properties` (`${VAR:default}`). Env (do not commit secrets):

| Var                                   | Required  | Notes                                                                                                                                                                                                  |
| ------------------------------------- | --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `DATABASE_URL`                        | no        | default `postgresql://127.0.0.1:5432/cookbook`. No scheme prefix: the API adds `r2dbc:` (queries) and `jdbc:` (Flyway)                                                                                 |
| `DATABASE_USER` / `DATABASE_PASSWORD` | no        | default `cookbook`                                                                                                                                                                                     |
| `DATABASE_MAX_POOL_SIZE`              | no        | default `10`                                                                                                                                                                                           |
| `DATABASE_MIN_IDLE`                   | no        | default `10`. Connections opened on the first query and kept (r2dbc-pool `minIdle` and `initialSize`)                                                                                                  |
| `DATABASE_MAX_IDLE_TIME`              | no        | default `PT-1S` (never). ISO-8601. Idle connections past it are closed, ignoring `DATABASE_MIN_IDLE`, so the next request reconnects                                                                   |
| `AUTO_MIGRATE`                        | no        | default `true`. Flyway on startup                                                                                                                                                                      |
| `WORKOS_CLIENT_ID`                    | for login | AuthKit client id                                                                                                                                                                                      |
| `WORKOS_API_KEY`                      | for login | WorkOS secret key. Login returns 503 when this or the client id is missing                                                                                                                             |
| `WORKOS_REDIRECT_URI`                 | no        | default `http://localhost:3000/api/v1/auth/callback`                                                                                                                                                   |
| `WORKOS_MOBILE_REDIRECT_URI`          | no        | default `http://localhost:8080/api/v1/auth/mobile/callback`. Add it to the WorkOS allowed redirect URIs. Must be reachable from the phone's browser: see Mobile, running on a device                                                  |
| `WORKOS_LOGOUT_RETURN_TO`             | no        | default `http://localhost:3000/`                                                                                                                                                                       |
| `WORKOS_API_BASE_URL`                 | no        | default `https://api.workos.com`                                                                                                                                                                       |
| `WORKOS_AUTHKIT_DOMAIN`               | for mcp   | AuthKit issuer, no trailing slash. `POST /api/v1/mcp` returns 503 when this, the client id, or the API key is missing                                                                                  |
| `MCP_RESOURCE_URL`                    | no        | default `http://127.0.0.1:8080/api/v1/mcp`. Access token `aud` must equal this string. Register it as a WorkOS Resource Indicator and set it as the default. Enable Client ID Metadata Documents       |
| `SESSION_TTL_SECONDS`                 | no        | default 7 days                                                                                                                                                                                         |
| `SESSION_CACHE_SECONDS`               | no        | default `60`, `0` = off. In-memory session cache per token. Logout invalidates at once; a row deleted outside the API (or by another replica) works until then                                         |
| `AGENT_TOKEN`                         | for agent | `Authorization: Bearer` maps to user `agent_local` / `agent@localhost`. `seed` creates that user. A missing or wrong token does not open a session. This is the direct API bearer, not the MCP login |
| `S3_ENDPOINT`                         | no        | default `http://127.0.0.1:8333`                                                                                                                                                                        |
| `S3_BUCKET`                           | no        | default `cookbook`                                                                                                                                                                                     |
| `S3_ACCESS_KEY` / `S3_SECRET_KEY`     | no        | default `cookbook`                                                                                                                                                                                     |
| `PHOTO_MAX_BYTES`                     | no        | default `5242880`. Larger uploads return 400 before `putObject`. The multipart limit (`PHOTO_MAX_BYTES_LIMIT`, default 16 MiB) only has to sit above it                                                  |

Commands:

- Server: `devenv --profile server up` (Postgres + SeaweedFS + Micronaut on `:8080`)
- Web only: `devenv tasks run web:dev` (Vite on `:3000`, server-rendered; the server calls the API at `API_ORIGIN`, default `http://127.0.0.1:8080`)
- Web: `devenv --profile web up` (Postgres + SeaweedFS + API + Vite on `:3000`, proxies `/api` → `:8080` unchanged)
- Storybook only: `devenv tasks run storybook:dev` (Storybook on `:6006`)
- Storybook: `devenv --profile storybook up` (Storybook process on `:6006`; Postgres and SeaweedFS still start)
- Web + Storybook: `devenv --profile web --profile storybook up` (`:3000` and `:6006`)
- All: `devenv --profile all up` (same as web)
- Manual: `gradle :apps:api:run` / `pnpm --filter web dev`
- Seed: `seed` (devenv script; runs `apps/api/db/seed.sql` through psql against the running dev Postgres; safe to rerun; run it after the API has migrated the database once). The API has no seed command
- Database shell: `pg` (devenv script; psql logged in as `cookbook` to the local `cookbook` database; extra args go to psql). The schema comes from the API's Flyway migrations on start. To reset, stop devenv, delete `.devenv/state/postgres`, run `devenv --profile server up`, then `seed`
- Tests: `gradle test` (`:apps:api:test`: JUnit 5 + `@MicronautTest`; Postgres and SeaweedFS run in Testcontainers, so Docker must be running. Also `:packages:workos:test`)
- JS install: on devenv enter (`languages.javascript.pnpm.install.enable`)
- JS check: `pnpm exec vp check` (Oxfmt, Oxlint, typecheck). Dev and build stay `pnpm --filter web dev` / `build`. Those scripts call `vp`.
- API client: `pnpm --filter web generate-api` (Orval, `client: solid-start`). Needs the API up. Reads `GET /api/v1/swagger/documentation.json`.
- API spec snapshot: `api-spec` (devenv script; needs the API up). Writes `packages/api-client/openapi/cookbook-v1.json`. Commit it.
- API client: `gradle :packages:api-client:openApiGenerate` (also runs before every compile). Tests: `gradle :packages:api-client:testAndroidHostTest` / `iosSimulatorArm64Test`.
- Android: `gradle :apps:mobile:androidApp:assembleDebug` (APK in `apps/mobile/androidApp/build/outputs/apk/debug`). API origin: `cookbook.apiUrl` (`-P`, `~/.gradle/gradle.properties`, or root `local.properties`), default `http://10.0.2.2:8080` (the emulator's host alias). Becomes `BuildConfig.API_URL`. May be a comma-separated list: the first is the default, debug Settings offers all as presets.
- iOS: open `apps/mobile/iosApp/iosApp.xcodeproj` and run the `iosApp` scheme. Its build phase (`build-shared.sh`) runs `gradle :apps:mobile:shared:embedAndSignAppleFrameworkForXcode` through `direnv exec` (run `direnv allow` once). CLI: `xcodebuild -project apps/mobile/iosApp/iosApp.xcodeproj -scheme iosApp -destination 'platform=iOS Simulator,name=iPhone 17' build`. Run `xcodebuild` from a shell without devenv loaded; the Nix clang/ld wrappers on `PATH` break the link. API origin: `COOKBOOK_API_URL` (`apps/mobile/iosApp/Config/Cookbook.xcconfig`, default `http://127.0.0.1:8080`; override in the gitignored `Config/Local.xcconfig` or as `xcodebuild … COOKBOOK_API_URL=…`). It becomes the `CookbookApiUrl` Info.plist key. Comma-separated list works as on Android.
- Web production: `pnpm --filter web build`, then `pnpm --filter web start` (`node dist/server/node.js`, `PORT` default 3000; proxies `/api` to `API_ORIGIN`).
- Containers: `docker/api/Dockerfile` (fat jar on a JRE 25 image, `:8080`) and `docker/web/Dockerfile` (Node SSR, `:3000`), pushed to GHCR by `.github/workflows/{api,web}.yml`.
- Native API: `gradle :apps:api:nativeCompile` (needs GraalVM 25 as `JAVA_HOME`/`GRAALVM_HOME`, not in devenv; binary `apps/api/build/native/nativeCompile/api`). `docker/api/Dockerfile.native` builds it in a GraalVM container onto distroless. `api.yml` builds it per architecture on native runners (no QEMU) and pushes the same image with a `-native` tag suffix (`latest-native`, `sha-<sha>-native`). Libraries rely on their own or the GraalVM reachability metadata; prefer ones that need no reflection (Micronaut Serde, generated code). A reflection-based library (Jackson data binding, kotlin-reflect) needs reachability metadata of its own.
- Kubernetes: Helm chart `charts/cookbook` (API + web Deployments and Services, optional Ingress or Gateway API `httpRoute`: `/api` and `/.well-known` → API, rest → web; `image.digest` pins a tag). Production runs it from `bieniucieniu/infra` (`clusters/rpi/apps/cookbook/helmrelease.yaml`, Flux, chart read from this repo's `master`), so a chart change on `master` deploys. Postgres and S3 are external (`api.env`); secrets via `api.existingSecret` or `api.secretEnv`. `publicUrl` (or the first ingress host) derives the WorkOS redirect, logout and MCP resource URLs. `helm lint charts/cookbook`.

## Version catalogs

Never pin versions in app/package `build.gradle.kts` or workspace `package.json` files. Catalog only.

### JVM — `gradle/libs.versions.toml`

```kotlin
implementation(libs.micronaut.dataR2dbc)
ksp(libs.micronaut.serdeProcessor)
alias(libs.plugins.kotlinMultiplatform)
alias(libs.plugins.micronautApplication)
```

Add version → `[versions]`. Add dep → `[libraries]` or `[plugins]`. Then `libs.*`. `io.micronaut.*` libraries (and the JDBC/R2DBC drivers, Flyway, Testcontainers) take their version from the Micronaut platform BOM (`micronaut` in `[versions]`), so their catalog entries have no `version.ref`.

Gradle module: `include(":apps:api")` or `include(":packages:foo")` in `settings.gradle.kts`. Path = project path (`:packages:foo` → `packages/foo`).

Server layout: `app/`, `core/`, `features/` under `apps/api/src/main/kotlin` (packages `com.bieniucieniu.cookbook.*`, no `com/...` dirs); tests in `src/test/kotlin`. Micronaut 5 on the JVM: Netty server, dependency injection and AOP generated by KSP (`ksp(...)` processors in `apps/api/build.gradle.kts`, `allOpen` for `@Singleton`, `@Controller`, `@Transactional`). Kotlin code is `suspend` / `Flow`; Reactor (`micronaut-reactor`, `kotlinx-coroutines-reactor`) sits underneath and shows up only at library edges (`awaitSingle()`). Entry point `app/Application.kt` (it also holds the `@OpenAPIDefinition`). Config: `application.properties` (no YAML). Each feature has a `@Controller` (`*Routing.kt`), `@Singleton` services, and a repository facade over an `@R2dbcRepository` query interface (`*Queries`, native `@Query` SQL with `@Introspected` row classes). Multi-statement writes are `@Transactional` suspend methods; an `ApiException` thrown inside rolls back. SQL errors go through `mapped {}` (`core/http/Errors.kt`): SQLSTATE 23505 and 23503 become 409. `ExceptionHandler`s turn `ApiException` into `{"errors": [...]}`, and a non-integer path or query id into 400 `"<name> must be an integer"`. JSON is Micronaut Serde (`@Serdeable`, Jackson annotations such as `@JsonProperty` on enum constants); responses include null and default-valued fields. DB: R2DBC (`r2dbc-postgresql`) for queries, R2DBC connections are pooled by `r2dbc-pool` (`r2dbc:pool:` URL, size `DATABASE_MAX_POOL_SIZE`, `DATABASE_MIN_IDLE` kept open with idle eviction off, TCP keepalive on; Micronaut Data `default-fetch-size=0` so a list query is one round trip). Independent reads in a request run in parallel (`coroutineScope { async {} }`), each on its own pooled connection. `SessionCache` keeps session rows in memory (`SESSION_CACHE_SECONDS`). JDBC is only for Flyway, which opens its own short-lived connections from `flyway.datasources.default.url` (no JDBC pool, no Hikari). Migrations: `apps/api/src/main/resources/db/migration/V<n>__name.sql`, applied on startup when `AUTO_MIGRATE` is on. A database created by the old sqlx4k runner is not migrated: drop and recreate it (demo data only). WorkOS: `packages/workos` (`com.bieniucieniu.cookbook.workos.WorkOS`: the official SDK's service and method names, all `suspend`, on Micronaut's `HttpClient` and Serde, no reflection; user management, organizations, memberships, SSO, events, audit logs, webhook signatures; tests `gradle :packages:workos:test` against a JDK `HttpServer` stub) behind the `WorkOsAuth` interface (`features/auth/WorkOsAuth.kt`). Its models are `@Serdeable(naming = SnakeCaseStrategy::class)`. S3: `aws.sdk.kotlin:s3` behind `PhotoStorage` (`features/photos/PhotoStorage.kt`), path-style, checksums only when required (SeaweedFS). Auth: micronaut-security with every route `@Secured(IS_ANONYMOUS)`; `SessionAuthenticationFetcher` turns the session into an `Authentication`, and services decide 401/403/404 from the `Actor` (`authentication.actor()`). OpenAPI: generated at build time by micronaut-openapi from `@Operation` / `@ApiResponse` / `@Tag` (KSP, JSON, `documentation.json`) and served as a static resource. KSP runs non-incrementally (`ksp.incremental=false`) so the spec always sees every controller. Built-in management endpoints are off; `/api/v1/health` is the probe.

Session rows and recipe grants stay in Postgres. The owner grants `read` or `write`. Delete and grant stay with the owner. A `private` recipe is hidden. A `public` recipe stays readable without a session. Recipe writes require a session. `AGENT_TOKEN` is a bearer session for `agent_local`. `POST /api/v1/mcp` is the remote MCP endpoint: one JSON-RPC body per request, JSON response, WorkOS AuthKit OAuth. Cursor points at `http://127.0.0.1:8080/api/v1/mcp` with no local process and no `AGENT_TOKEN`. The access token is an AuthKit RS256 JWT, verified in the API against `{WORKOS_AUTHKIT_DOMAIN}/oauth2/jwks` (issuer, `aud` = `MCP_RESOURCE_URL`, expiry; `features/mcp/AccessToken.kt`, JDK `SHA256withRSA`). There is no token introspection. In WorkOS, enable Client ID Metadata Documents and Dynamic Client Registration so MCP clients register themselves; no client id or secret goes in the client config. The signed-in WorkOS user is upserted and the tool runs as that user. Catalog stays open. Photos go to the SeaweedFS bucket `cookbook` at `photos/{storageKey}`. The browser talks to the API, not S3.

## Mobile

`apps/mobile/shared` is the KMP module (Android library via `com.android.kotlin.multiplatform.library`, `iosArm64`, `iosSimulatorArm64`, static framework `Shared`). It holds all UI: Compose Multiplatform, JetBrains `navigation-compose` with `@Serializable` routes, JetBrains lifecycle ViewModels, Koin (core graph in `di/AppModule.kt`, one module per feature). `apps/mobile/androidApp` only hosts `App()` (AGP 9 forbids `com.android.application` in a KMP module). `apps/mobile/iosApp` only hosts `MainViewController(glass:)`. Packages are `com.bieniucieniu.cookbook.mobile.*` with no `com/...` dirs.

Layout of `shared/src/commonMain/kotlin`: `App.kt` (host entry, per-origin Koin graph); `app/` (shell: `AppShell` with theme, snackbar and NavHost, `NavControllerNavigator`, `TopLevel` + `AppScaffold`, `DeepLinks`); `feature/<name>/` (its routes, `NavGraphBuilder.<name>Graph(…)`, Koin module, screens and view models: `recipes/{home,list,detail,cook,settings}`, `editor`, `settings`); `ui/` (shared UI: `common`, `glass`, `theme`, `icons`, `nav` with `AppNavigator` and the destination helpers); `data/`, `domain/`, `auth/`, `platform/` (core). Features never import each other: cross-feature moves go through `AppNavigator`, whose one implementation owns the back stack rules. `kotlin.mpp.applyDefaultHierarchyTemplate=false` stays: wire `iosMain`/`iosTest` with `dependsOn` by hand.

Look: Material 3 on both platforms, the same Compose screens everywhere. Android 12+ uses dynamic (wallpaper) color; older Android and iOS use the brand scheme in `ui/theme/Color.kt`, copied from `apps/web/src/m3-tokens.css` (iOS exposes no system palette). Liquid Glass is an iOS accent only on floating chrome (top bar, cook toolbar, FAB, Save); glass is tinted with M3 `primary`. Icons are Tabler outline (`ui/icons/Tabler.kt`, generated from `@tabler/icons` SVGs, as on the web). Recipe logic (`domain/`: graph, summary, units, draft, warnings, draft actions) is a Kotlin port of the web's `lib/recipe-*.ts` and `builder/actions.ts`; change both together (`commonTest` holds the shared cases). Layout follows the web's breakpoints (`ui/common/widthClass()`, 600/840/1200/1600 dp); from expanded width the list and recipe show side by side, and the editor splits summary | step.

Settings (`feature/settings/`, route `Settings`, a pushed screen from the gear in the list's top bar) holds the account, theme and text size. Debug builds (Android `BuildConfig.DEBUG`, iOS `Platform.isDebugBinary`) also get an API origin field there: the host passes an `ApiOriginStore` (SharedPreferences / NSUserDefaults, outside the cache database because the graph is built from it) to `App`, and a switch signs out, clears the cache, calls `stopKoin()`, clears the host's view model store, and rebuilds the graph keyed on the origin. Release builds pass no store and always use the build's origin.

Navigation: JetBrains `navigation-compose` with type-safe `@Serializable` routes in each feature's `*Routes.kt` (no string routes). Features declare destinations with `screen<T>` (pushed from the side: every full screen, cook mode and the editor included) or `sheet<T>` (a dialog destination drawn by `SheetFrame`: bottom sheet on phones, centred card from expanded widths, edge to edge, one colour; content draws on it directly, no `Scaffold`). Sheets are for extra details or a few simple actions (buttons) only; anything with inputs or several steps (settings, recipe settings) is a `screen`. None exist yet from `ui/nav/Destinations.kt`, never bare `composable`/`dialog`, so the shell needs no per-route layout checks. Top-level areas are `TopLevel` entries, each a nested graph (`RecipesGraph`); a second entry turns on `AppScaffold`'s navigation bar / rail, and `navigateTo(TopLevel)` saves and restores each area's stack. The recipes home (`RecipesHome(id?)`) is one destination holding the list and detail in a Material 3 adaptive `ListDetailPaneScaffold` (side by side from expanded widths); picks move its pane navigator, not the back stack, and pane back uses `NavigationBackHandler` (`NavigableListDetailPaneScaffold` is Android-only in adaptive 1.3). Cook mode pages lanes with a `HorizontalPager` (paging is not navigation, so system back leaves cook mode). Deep links mirror the web's routes (`/recipes/:id`, `/recipes/:id/:step`, `/recipes/new`, `/recipes/:id/edit`) as `https://…` or `cookbook://recipes/…`: hosts pass them to `DeepLinks.open` (Android intent filter for `cookbook://recipes`, iOS `CFBundleURLTypes` + `onOpenURL`), `parseDeepLink` reads them, and `AppNavigator.open` builds the back stack. Universal / App Links are not set up.

State: app-wide services are Koin singles (`Stores`, `RecipeRepository`, `AuthRepository`, `Prefs`, `Messenger`, `CookTimers`); screens own view models. One-off messages go through `Messenger` (view models report their own failures; the shell shows them in its snackbar, and a message with an `owner` job is withdrawn when that view model goes). The recipes home holds one `RecipeViewModel` per recipe id (`recipeViewModel(id, owner)`), shared by the detail pane and cook mode, so the cooks count and check marks carry over. `CookTimers` is app-wide: timers keep running and announce themselves outside cook mode.

Data: Store5 stores (`data/Stores.kt`) fetch through `CookbookApi` with a SQLDelight source of truth (`CookbookCache`, `src/commonMain/sqldelight`: JSON rows keyed by kind and key, plus `pref` for theme, text size, and editor autosave). Writes go through `RecipeRepository`, then refetch what changed. Sign-out clears the cache. Photo upload is a hand-written multipart call (the generated `uploadPhoto` takes a string). The iOS target links `-lsqlite3` (Xcode `OTHER_LDFLAGS`).

Mobile auth: dedicated routes in `features/auth/MobileAuthRouting.kt`, separate from the web cookie flow. `GET /auth/mobile/login?code_challenge=` (the app's S256 PKCE challenge; the server keeps its own WorkOS PKCE in `mobile_auth_attempts`) → AuthKit → `GET /auth/mobile/callback` → `cookbook://auth?code=` (one-time, 60 s, hash in `mobile_auth_handoffs`) → `POST /auth/mobile/token {code, codeVerifier}` → `{token, expiresAt}`. The token is a normal session, sent as `Authorization: Bearer`; `SessionService` accepts it (after the `AGENT_TOKEN` check). `POST /auth/mobile/logout` deletes it. The app opens the login in ASWebAuthenticationSession (iOS) or a Custom Tab with a `cookbook://auth` intent filter on `MainActivity` (Android), and keeps the token in the Keychain / an Android Keystore-wrapped preference.

Liquid Glass: `ui/glass/GlassComponents.kt` declares `GlassTopBar` (action menus: a native SwiftUI `Menu` in the glass bar on iOS, so it grows out of the glass button; an M3 `DropdownMenu` on Android; a menu pick reaches Kotlin as `onItem("action/index")`), `GlassButton`, `GlassToolbar`, and `GlassFab`. Android actuals are Material 3. iOS actuals embed SwiftUI through `NativeGlassFactory` (Kotlin interface, implemented by `iosApp/Glass/GlassFactory.swift`), with `GlassNavigationBar.swift` / `GlassButton.swift` / `GlassToolbar.swift` using `glassEffect`, `GlassEffectContainer`, `.glass` / `.glassProminent` on iOS 26 and materials before. New native components follow the same split: `expect` composable, factory method, handle with `update`. Navigation slides (push from the right, pop back; `NavMotion` in `ui/glass/GlassVisibility.kt`). `screen` wraps content in `GlassHost(entry.id)` so `ScreenBar` knows its screen; a destination with several screens (the recipes panes) gives each a key and names the one that owns the hosted bar with `HostedBarKey` (null when side by side: each pane draws its own, `LocalInPane`). In a sheet (`LocalSheet`), `ScreenBar` draws a plain Compose `SheetHeader`, since dialogs sit above the glass views. The top bar is not part of the stack: screens call `ScreenBar(title, onBack, actions)` in their scaffold's `topBar` slot, which registers a config under the screen's back stack entry and only reserves the bar's height; one `HostedTopBar` above the `NavHost` (`ui/glass/ScreenBar.kt`) shows the config of the top non-dialog entry, and on iOS the glass morphs between screens.

iOS native view layers: Compose draws the whole app into one Metal canvas, and an interop view (`UIKitView` / `UIKitViewController`) is a real `UIView` either fully under it or fully over it. By default it sits under the canvas behind a cut-out: Compose stacking works, but a clear background shows the white window, not Compose content, so glass cannot sample anything. The glass views use `placedAsOverlay = true` (`glassInteropProperties`): clear backgrounds and `glassEffect` work, but the view covers every composable in its area. `zIndex`, draw order, and `NavHost` transitions do not move it. Compose `Dialog`, `Popup`, `ModalBottomSheet`, and menus are separate layers above it; the snackbar, scrims, and page content are not, so keep them clear of glass (the snackbar's bottom padding). Compose `graphicsLayer` alpha, scale, and rotation do not reach a native view; only its position and size do, so animate it in SwiftUI through the handle's `update`.

Where to use SwiftUI: prefer native views for chrome that lives outside the navigation stack, the top bar and bottom bars hosted above the `NavHost` (like `HostedTopBar`), where the next screen never has to cover them. Do not put overlay native views inside a `composable<…>` destination: during a push or pop the outgoing screen's view stays above the incoming screen. Inside a destination, use Material 3, a default (non-overlay) interop view for opaque content, or hoist the element into a hosted bar that screens register with, as `ScreenBar` does. If a destination must hold one (the cook `GlassToolbar` and side-by-side pane top bars do today), hide it while the destination's `AnimatedContentScope` transition is running, and show it only when the screen has settled (`CookScreen(settled = !transition.isRunning)`). It then animates in by itself: the Android actual with `AnimatedVisibility`, the iOS one in SwiftUI (`ToolbarHost`'s `onAppear`), since Compose fades and scales do not reach a native view. A Compose stand-in can fill the gap while it is hidden.

`:packages:api-client` is generated by OpenAPI Generator (`kotlin`, `library=multiplatform`) from the committed spec into `build/generated/openapi`. Never edit or commit generated code. Fix generator issues with config options or templates in `packages/api-client/openapi/`. `CookbookApi(baseUrl, httpClient)` takes a caller-owned `HttpClient` (`defaultHttpClient()`: Android engine on Android, Darwin on iOS). Android SDK is not in devenv (the Nix store is read-only, so IDEA cannot add an emulator or platforms to it). Install it with IDEA / Android Studio's SDK Manager; IDEA writes `sdk.dir` to the gitignored `local.properties`, or set `ANDROID_HOME`. Without an SDK, `settings.gradle.kts` leaves out `:packages:api-client` and `:apps:mobile:*`, so the server build and `gradle test` still work. Android `compileSdk` (catalog `android-compileSdk` + `android-compileSdkMinor`, currently 37.1, in the mobile modules) follows the newest AndroidX/Compose requirement; install that platform in the SDK Manager.

### Mobile: running on a device

The app talks to one API origin, set at build time (Android `cookbook.apiUrl`, iOS `COOKBOOK_API_URL`; see Commands). The API listens on `0.0.0.0:8080`. Mobile login also sends the phone's browser to `WORKOS_MOBILE_REDIRECT_URI`, so that URL must be reachable from the phone and listed in WorkOS. Keep the app's API origin and the redirect URI on the same host.

| Setup | App API origin | `WORKOS_MOBILE_REDIRECT_URI` | Notes |
| ----- | -------------- | ---------------------------- | ----- |
| Android emulator | `http://10.0.2.2:8080` (default) | `http://localhost:8080/api/v1/auth/mobile/callback` (default) | Run `adb reverse tcp:8080 tcp:8080` so the emulator's browser reaches the redirect on `localhost` |
| iOS simulator | `http://127.0.0.1:8080` (default) | default | Shares the Mac's network |
| Android phone (USB or wireless adb) | `http://localhost:8080` | default | `adb reverse tcp:8080 tcp:8080`; rerun after reconnecting |
| Phone on the same Wi-Fi | `http://<mac>.local:8080` or the Mac's LAN IP | `http://<mac>.local:8080/api/v1/auth/mobile/callback` | macOS firewall must allow the API. iOS asks for Local Network access. Guest or corporate Wi-Fi often blocks it |
| Any phone, any network (needed for login on an iOS device) | the tunnel's `https://` URL | `https://<tunnel>/api/v1/auth/mobile/callback` | ngrok, `cloudflared tunnel`, or Tailscale Funnel to `localhost:8080`. Use a fixed tunnel name so the WorkOS redirect stays registered |

Cleartext HTTP: Android debug builds allow it to any host (`src/debug/res/xml/network_security_config.xml`); release builds are HTTPS only. iOS allows it only for local networking (`NSAllowsLocalNetworking`: localhost, `.local`, LAN IPs), so a tunnel must be HTTPS. After changing `WORKOS_MOBILE_REDIRECT_URI`, restart the API.

## API versions

Every endpoint is under a version prefix: `/api/v1/...` (`ApiVersion.V1` in `apps/api/src/main/kotlin/app/ApiVersion.kt`). Each `@Controller` is mounted at `ApiVersion.V1`. Only `/.well-known/oauth-*` stays at the host root, because OAuth discovery looks there. A breaking change ships as a new prefix (`/api/v2`) mounted next to v1, with its own OpenAPI document, so v1 clients keep working. Paths below are relative to the version prefix.

`/`, `/health`, public recipe reads, `GET /photos/{id}` for a public recipe, and catalog reads and writes are public. `/auth/*`, recipe writes, `POST /photos`, step comments, and `/recipes/{id}/grants` are not. OpenAPI is generated at build time by micronaut-openapi from the controllers' `@Operation` / `@ApiResponse` / `@Tag` annotations and served as JSON at `GET /api/v1/swagger/documentation.json`. MCP and the well-known routes are `@Hidden`. Enums are named components (`GateMode`, `RecipeVisibility`, …), ids are `int64`, and non-null fields are required. That document is the cookbook API. Web generates a client from it with Orval (`apps/web/orval.config.ts`, `client: solid-start`: `query()` reads from `@solidjs/router`). UI is vendored from [solidx](https://github.com/bieniucieniu/solidx) `packages/kit` (Solid 2 on ui-sdk), not an npm import. Web is Solid 2 in start mode (`@solidjs/vite-plugin` with SSR) on `@solidjs/router` 2. Vite+ (`vp`) is the JS toolchain: dev, build, format, lint. Root `vite.config.ts` owns `lint` and `fmt`. Before editing `apps/web`, read [apps/web/AGENTS.md](../apps/web/AGENTS.md). JSX looks like React. Components run once and updates are fine-grained. Do not write React.

### JS — pnpm catalog in `pnpm-workspace.yaml`

```json
"solid-js": "catalog:"
```

Add version under `catalog:` in `pnpm-workspace.yaml`. `catalogMode: strict` — `pnpm add` without a catalog entry fails. Then `catalog:` in that package's `package.json`.

Workspace globs: `apps/*`, `packages/*`. Only dirs with `package.json` are pnpm packages. Kotlin dirs stay Gradle-only.

Internal JS packages: `"@cookbook/foo": "workspace:*"`. Name `@cookbook/<dir>`. App `apps/web` package name is `web`.

## Recipes

Step graph, ingredient and tool dictionaries, alternatives, search facts, and timing: [recipes.md](recipes.md). Migrations in `apps/api/src/main/resources/db/migration` (`V1__init.sql`, …). Production has applied them: never edit an existing migration (Flyway checks each file's checksum and the API refuses to start on a mismatch); add the next `V<n>__name.sql`. Live tables include `recipes` (`description`, `notes`, `visibility`, `owner_id`), the step graph (`recipe_nodes.key`), step swaps (`node_ingredient_alts`, `node_tool_alts`), `recipe_photos`, and `recipe_step_comments` (keyed by `recipe_id` + `step_key`). SeaweedFS (`weed mini`, data dir `.devenv/state/seaweed`, volume port `8081`, S3 port `8333`, identity `cookbook` / `cookbook`) starts with devenv. The server profile starts after Postgres and SeaweedFS. Ready check is `GET :9333/cluster/status`.

## Conventions

- JVM group: `com.bieniucieniu.cookbook`
- JS scope: `@cookbook`
- Do not add Gradle wrapper or Corepack
- UI change: verify in browser, not screenshot-only
- Do not invent extra packages
