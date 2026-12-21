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

| Var                                   | Required  | Notes                                                                                                                                                                                                |
| ------------------------------------- | --------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `DATABASE_URL`                        | no        | default `postgresql://127.0.0.1:5432/cookbook`. No scheme prefix: the API adds `r2dbc:` (queries) and `jdbc:` (Flyway)                                                                               |
| `DATABASE_USER` / `DATABASE_PASSWORD` | no        | default `cookbook`                                                                                                                                                                                   |
| `DATABASE_MAX_POOL_SIZE`              | no        | default `10`. Also the connections opened at startup and kept (r2dbc-pool `initialSize`, `minIdle`)                                                                                                  |
| `DATABASE_MAX_IDLE_TIME`              | no        | default `PT-1S` (never). ISO-8601. Idle connections past it are closed, even those of the minimum pool, so the next request reconnects                                                               |
| `AUTO_MIGRATE`                        | no        | default `true`. Flyway on startup                                                                                                                                                                    |
| `WORKOS_CLIENT_ID`                    | for login | AuthKit client id                                                                                                                                                                                    |
| `WORKOS_API_KEY`                      | for login | WorkOS secret key. Login returns 503 when this or the client id is missing                                                                                                                           |
| `WORKOS_REDIRECT_URI`                 | no        | default `http://localhost:3000/api/v1/auth/callback`                                                                                                                                                 |
| `WORKOS_MOBILE_REDIRECT_URI`          | no        | default `http://localhost:8080/api/v1/auth/mobile/callback`. Add it to the WorkOS allowed redirect URIs. Must be reachable from the phone's browser: see Mobile, running on a device                 |
| `WORKOS_LOGOUT_RETURN_TO`             | no        | default `http://localhost:3000/`                                                                                                                                                                     |
| `WORKOS_API_BASE_URL`                 | no        | default `https://api.workos.com`                                                                                                                                                                     |
| `WORKOS_AUTHKIT_DOMAIN`               | for mcp   | AuthKit issuer, no trailing slash. `POST /api/v1/mcp` returns 503 when this, the client id, or the API key is missing                                                                                |
| `MCP_RESOURCE_URL`                    | no        | default `http://127.0.0.1:8080/api/v1/mcp`. Access token `aud` must equal this string. Register it as a WorkOS Resource Indicator and set it as the default. Enable Client ID Metadata Documents     |
| `SESSION_TTL_SECONDS`                 | no        | default 7 days                                                                                                                                                                                       |
| `SESSION_CACHE_SECONDS`               | no        | default `60`, `0` = off. In-memory session cache per token. Logout invalidates at once; a row deleted outside the API (or by another replica) works until then                                       |
| `AGENT_TOKEN`                         | for agent | `Authorization: Bearer` maps to user `agent_local` / `agent@localhost`. `seed` creates that user. A missing or wrong token does not open a session. This is the direct API bearer, not the MCP login |
| `S3_ENDPOINT`                         | no        | default `http://127.0.0.1:8333`                                                                                                                                                                      |
| `S3_BUCKET`                           | no        | default `cookbook`                                                                                                                                                                                   |
| `S3_ACCESS_KEY` / `S3_SECRET_KEY`     | no        | default `cookbook`                                                                                                                                                                                   |
| `PHOTO_MAX_BYTES`                     | no        | default `5242880`. Larger uploads return 400 before `putObject`. The multipart limit (`PHOTO_MAX_BYTES_LIMIT`, default 16 MiB) only has to sit above it                                              |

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
- Containers: `docker/api/Dockerfile` (GraalVM native image on distroless, `:8080`) and `docker/web/Dockerfile` (Node SSR, `:3000`), pushed to GHCR by `.github/workflows/{api,web}.yml`.
- Native API: `gradle :apps:api:nativeCompile` (needs GraalVM 25 as `JAVA_HOME`/`GRAALVM_HOME`, not in devenv; binary `apps/api/build/native/nativeCompile/api`). `docker/api/Dockerfile` builds it in a GraalVM container onto distroless; it is the only API image. `api.yml` builds it per architecture on native runners (no QEMU) and joins the digests into one multi-arch tag set (`latest`, `sha-<sha>`, branch, semver). Libraries rely on their own or the GraalVM reachability metadata; prefer ones that need no reflection (Micronaut Serde, generated code). A reflection-based library (Jackson data binding, kotlin-reflect) needs reachability metadata of its own.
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

Server layout: `app/`, `core/`, `features/` under `apps/api/src/main/kotlin` (packages `com.bieniucieniu.cookbook.*`, no `com/...` dirs); tests in `src/test/kotlin`. Micronaut 5 on the JVM: Netty server, dependency injection and AOP generated by KSP (`ksp(...)` processors in `apps/api/build.gradle.kts`, `allOpen` for `@Singleton`, `@Controller`, `@Transactional`). Kotlin code is `suspend` / `Flow`; Reactor (`micronaut-reactor`, `kotlinx-coroutines-reactor`) sits underneath and shows up only at library edges (`awaitSingle()`). Entry point `app/Application.kt` (it also holds the `@OpenAPIDefinition`). Config: `application.properties` (no YAML). Each feature has a `@Controller` (`*Routing.kt`), `@Singleton` services, and a repository facade over an `@R2dbcRepository` query interface (`*Queries`, native `@Query` SQL with `@Introspected` row classes). Multi-statement writes are `@Transactional` suspend methods; an `ApiException` thrown inside rolls back. SQL errors go through `mapped {}` (`core/http/Errors.kt`): SQLSTATE 23505 and 23503 become 409. `ExceptionHandler`s turn `ApiException` into `{"errors": [...]}`, and a non-integer path or query id into 400 `"<name> must be an integer"`. JSON is Micronaut Serde (`@Serdeable`, Jackson annotations such as `@JsonProperty` on enum constants); responses include null and default-valued fields. DB: R2DBC (`r2dbc-postgresql`) for queries, R2DBC connections are pooled by `r2dbc-pool` (`r2dbc:pool:` URL, size `DATABASE_MAX_POOL_SIZE`, all of it opened at startup and kept with idle eviction off, TCP keepalive on; Micronaut Data `default-fetch-size=0` so a list query is one round trip). Independent reads in a request run in parallel (`coroutineScope { async {} }`), each on its own pooled connection. `SessionCache` keeps session rows in memory (`SESSION_CACHE_SECONDS`). JDBC is only for Flyway, which opens its own short-lived connections from `flyway.datasources.default.url` (no JDBC pool, no Hikari). Migrations: `apps/api/src/main/resources/db/migration/V<n>__name.sql`, applied on startup when `AUTO_MIGRATE` is on. A database created by the old sqlx4k runner is not migrated: drop and recreate it (demo data only). WorkOS: `packages/workos` (`com.bieniucieniu.cookbook.workos.WorkOS`: the official SDK's service and method names, all `suspend`, on Micronaut's `HttpClient` and Serde, no reflection; user management, organizations, memberships, SSO, events, audit logs, webhook signatures; tests `gradle :packages:workos:test` against a JDK `HttpServer` stub) behind the `WorkOsAuth` interface (`features/auth/WorkOsAuth.kt`). Its models are `@Serdeable(naming = SnakeCaseStrategy::class)`. S3: `aws.sdk.kotlin:s3` behind `PhotoStorage` (`features/photos/PhotoStorage.kt`), path-style, checksums only when required (SeaweedFS). Auth: micronaut-security with every route `@Secured(IS_ANONYMOUS)`; `SessionAuthenticationFetcher` turns the session into an `Authentication`, and services decide 401/403/404 from the `Actor` (`authentication.actor()`). OpenAPI: generated at build time by micronaut-openapi from `@Operation` / `@ApiResponse` / `@Tag` (KSP, JSON, `documentation.json`) and served as a static resource. KSP runs non-incrementally (`ksp.incremental=false`) so the spec always sees every controller. Built-in management endpoints are off; `/api/v1/health` is the probe.

Session rows and recipe grants stay in Postgres. The owner grants `read` or `write`. Delete and grant stay with the owner. A `private` recipe is hidden. A `public` recipe stays readable without a session. Recipe writes require a session. `AGENT_TOKEN` is a bearer session for `agent_local`. `POST /api/v1/mcp` is the remote MCP endpoint: one JSON-RPC body per request, JSON response, WorkOS AuthKit OAuth. Cursor points at `http://127.0.0.1:8080/api/v1/mcp` with no local process and no `AGENT_TOKEN`. The access token is an AuthKit RS256 JWT, verified in the API against `{WORKOS_AUTHKIT_DOMAIN}/oauth2/jwks` (issuer, `aud` = `MCP_RESOURCE_URL`, expiry; `features/mcp/AccessToken.kt`, JDK `SHA256withRSA`). There is no token introspection. In WorkOS, enable Client ID Metadata Documents and Dynamic Client Registration so MCP clients register themselves; no client id or secret goes in the client config. The signed-in WorkOS user is upserted and the tool runs as that user. Catalog stays open. Photos go to the SeaweedFS bucket `cookbook` at `photos/{storageKey}`. The browser talks to the API, not S3.

## Mobile

`apps/mobile/shared` is the KMP module (Android library via `com.android.kotlin.multiplatform.library`, `iosArm64`, `iosSimulatorArm64`, static framework `Shared`). It holds the screens (Compose Multiplatform), JetBrains lifecycle ViewModels and Koin (core graph in `di/AppModule.kt`, one module per feature). `apps/mobile/androidApp` only hosts `App()` (AGP 9 forbids `com.android.application` in a KMP module). `apps/mobile/iosApp` is the SwiftUI app that navigates between those screens. Packages are `com.bieniucieniu.cookbook.mobile.*` with no `com/...` dirs.

Separation: `commonMain` holds what is the same on both platforms: screens (composables taking plain callbacks), view models, `data/`, `domain/`, `auth/`, Koin modules, and pure logic (`parseDeepLink`). Navigation and screen chrome are written per platform in its own idiom: Android uses navigation-compose (`androidMain`), iOS uses SwiftUI (`iosApp/iosApp/Navigation`). Do not add a shared class that hides how each platform navigates or draws its chrome; duplicating a little between the two is fine. Logic that is the same on both platforms with no platform idiom still goes in `commonMain`.

Layout of `shared/src/commonMain/kotlin`: `feature/<name>/` (screens, view models, `<Name>Module.kt` Koin module: `recipes/{list,detail,cook,settings}`, `editor`, `settings`); `app/DeepLinks.kt` (`DeepLink`, `parseDeepLink`); `ui/` (shared UI: `common`, `glass` (the `expect` chrome screens call: `ScreenBar`, `GlassToolbar`, `GlassButton`, `GlassFab`), `theme`, `icons`); `data/`, `domain/`, `auth/`, `platform/` (core). `androidMain` adds Android's shell: `App.kt` (per-origin Koin graph), `app/` (`AppShell` with theme, snackbar and NavHost, `NavControllerNavigator`, `TopLevel` + `AppScaffold`, `DeepLinkNavigation.kt`), `ui/nav/` (`AppNavigator`, `Destinations.kt`), each feature's `*Routes.kt` and `*Graph.kt`, and `ui/glass/` (`ScreenBar.android.kt` with `TopBarHost`/`HostedTopBar`, `GlassVisibility.kt`). `iosMain/kotlin/ios/` is what Swift calls: `IosApp` (Koin start, origin switch, theme and message observers, per-recipe view model stores), `Screens` (one `ComposeUIViewController` factory per destination), `ScreenHost.kt` (`ScreenHandle`: the bar state a screen asks SwiftUI for). Features never import each other: cross-feature moves are callbacks wired by each platform's navigation. `kotlin.mpp.applyDefaultHierarchyTemplate=false` stays: wire `iosMain`/`iosTest` with `dependsOn` by hand.

Look: Material 3 screens on both platforms. Android 12+ uses dynamic (wallpaper) color; older Android and iOS use the brand scheme in `ui/theme/Color.kt`, copied from `apps/web/src/m3-tokens.css` (iOS exposes no system palette). On iOS the bars are native SwiftUI (Liquid Glass on iOS 26), tinted with the brand `primary`. Icons are Tabler outline (`ui/icons/Tabler.kt`, generated from `@tabler/icons` SVGs, as on the web); iOS bar items use SF Symbols (`GlassAction.systemImage`). Recipe logic (`domain/`: graph, summary, units, draft, warnings, draft actions) is a Kotlin port of the web's `lib/recipe-*.ts` and `builder/actions.ts`; change both together (`commonTest` holds the shared cases). Layout follows the web's breakpoints (`ui/common/widthClass()`, 600/840/1200/1600 dp): list columns grow with width, and from expanded width the editor splits summary | step.

Settings (`feature/settings/`, route `Settings`, a pushed screen from the gear in the list's top bar) holds the account, theme and text size. Debug builds (Android `BuildConfig.DEBUG`, iOS `Platform.isDebugBinary`) also get an API origin field there: the host passes an `ApiOriginStore` (SharedPreferences / NSUserDefaults, outside the cache database because the graph is built from it) to `App`, and a switch signs out, clears the cache, calls `stopKoin()`, clears the host's view model store, and rebuilds the graph keyed on the origin. Release builds pass no store and always use the build's origin.

Navigation: one stack on both platforms, no list/detail panes. Each platform has its own route types for the same destinations:

| Destination        | Android (`@Serializable`, `androidMain`) | iOS (`Route`, `Router.swift`) | Web                                 |
| ------------------ | ---------------------------------------- | ----------------------------- | ----------------------------------- |
| Recipe list (root) | `RecipeList`                             | stack root                    | `/`                                 |
| Recipe             | `Recipe(id)`                             | `.recipe(id:)`                | `/recipes/:id`                      |
| Cook               | `Cook(id, step?)`                        | `.cook(id:step:)`             | `/recipes/:id/:step`                |
| Editor             | `Editor(id?)`                            | `.editor(id:)`                | `/recipes/new`, `/recipes/:id/edit` |
| Recipe settings    | `RecipeSettings(id)`                     | `.recipeSettings(id:)`        |                                     |
| Settings           | `Settings`                               | `.settings`                   |                                     |
| Editor: made with   | `EditorMaker(editorId?, ingredientId)`   | `.editorMaker(id:ingredientId:)` |                                     |
| Editor: goes with   | `EditorLinks(editorId?)`                 | `.editorLinks(id:)`           |                                     |

Cook's `step` is only the page cook mode opens on (a link to step 4 lands there). Paging does not write it back, and system back leaves cook mode. Sheets are for extra details or a few simple actions (buttons) only; anything with inputs or several steps is a pushed screen. Deep links mirror the web's routes as `https://…` or `cookbook://recipes/…`. `parseDeepLink` (shared) reads them, and each platform builds the stack as if tapped there: the recipe under cook mode or the editor. Universal / App Links are not set up.

Android: JetBrains `navigation-compose`. Features declare destinations with `screen<T>` (pushed from the side) or `sheet<T>` (a dialog destination drawn by `SheetFrame`: bottom sheet on phones, centred card from expanded widths, content draws on it directly, no `Scaffold`) from `ui/nav/Destinations.kt`, never bare `composable`/`dialog`. `AppNavigator` (one implementation, `NavControllerNavigator`) owns the back stack rules. Top-level areas are `TopLevel` entries, each a nested graph (`RecipesGraph`); a second entry turns on `AppScaffold`'s navigation bar / rail, and `navigateTo(TopLevel)` saves and restores each area's stack. `MainActivity` passes links to `DeepLinks.open` (intent filter for `cookbook://recipes`), and `AppNavigator.open` builds the stack. Screens call `ScreenBar(title, onBack, actions)` in their scaffold's `topBar` slot. It registers a config under the screen's back stack entry and only reserves the bar's height, and one `HostedTopBar` above the `NavHost` shows the top screen's bar (Material 3).

iOS: the official SwiftUI pattern. `RootView` holds one `NavigationStack(path: $router.path)` rooted at the list with `.navigationDestination(for: Route.self)`. `Router` is a plain `@Observable` (`path`, plus `sheet` as separate optional state, never part of the stack) passed down with `.environment(router)`, and its moves (`push`, `pushOnce`, `pop`, `show(recipe:)`, `leaveCook`, `open(link)`) are Swift. Each destination (`Destinations.swift`) is a `ComposeScreen` built from a Kotlin `Screens` factory, passing the router's moves as callbacks. `ComposeScreen` hosts the screen's own `ComposeUIViewController` (`.ignoresSafeArea()`, so content runs under the bars and the safe area reaches the Compose `Scaffold` as padding). The iOS `ScreenBar` actual draws nothing and publishes title and actions to the screen's `ScreenHandle`. SwiftUI shows them as the native inline title and `ToolbarItem`s (menus via `GlassBarButton`, the prominent action with `.glassProminent`). Back is the system's back button and swipe. `RootView.onOpenURL` handles links (the login callback stays with its `ASWebAuthenticationSession`). A debug origin switch bumps `IosApp.generation`, and `AppRoot` rebuilds `RootView` with `.id(generation)`.

State: app-wide services are Koin singles (`Stores`, `RecipeRepository`, `AuthRepository`, `Prefs`, `Messenger`, `CookTimers`); screens own view models. One-off messages go through `Messenger` (view models report their own failures; a message with an `owner` job is withdrawn when that view model goes). Android shows them in the shell's snackbar; iOS in a SwiftUI toast (`Navigation/Toast.swift`, fed by `IosApp.observeMessages`). The editor and its pickers (made with, goes with) share one `EditorViewModel` per recipe id (`editorViewModel(id, owner)`): on Android the owner is the `Editor` back stack entry (`AppNavigator.editorEntry()`), on iOS `IosApp.editorOwner(id)` (-1 for a new recipe), released by `Router` once no editor route is left. Recipe and cook mode share one `RecipeViewModel` per recipe id (`recipeViewModel(id, owner)`), so the cooks count and check marks carry over. On Android the owner is the `Recipe(id)` back stack entry. On iOS each screen has its own controller, so the owner is `IosApp.recipeOwner(id)`, and `Router` releases it once no route shows that recipe. `CookTimers` is app-wide: timers keep running and announce themselves outside cook mode.

Data: Store5 stores (`data/Stores.kt`) fetch through `CookbookApi` with a SQLDelight source of truth (`CookbookCache`, `src/commonMain/sqldelight`: JSON rows keyed by kind and key, plus `pref` for theme, text size, and editor autosave). Writes go through `RecipeRepository`, then refetch what changed. Sign-out clears the cache. Photo upload is a hand-written multipart call (the generated `uploadPhoto` takes a string). The iOS target links `-lsqlite3` (Xcode `OTHER_LDFLAGS`).

Mobile auth: dedicated routes in `features/auth/MobileAuthRouting.kt`, separate from the web cookie flow. `GET /auth/mobile/login?code_challenge=` (the app's S256 PKCE challenge; the server keeps its own WorkOS PKCE in `mobile_auth_attempts`) → AuthKit → `GET /auth/mobile/callback` → `cookbook://auth?code=` (one-time, 60 s, hash in `mobile_auth_handoffs`) → `POST /auth/mobile/token {code, codeVerifier}` → `{token, expiresAt}`. The token is a normal session, sent as `Authorization: Bearer`; `SessionService` accepts it (after the `AGENT_TOKEN` check). `POST /auth/mobile/logout` deletes it. The app opens the login in ASWebAuthenticationSession (iOS) or a Custom Tab with a `cookbook://auth` intent filter on `MainActivity` (Android), and keeps the token in the Keychain / an Android Keystore-wrapped preference.

Liquid Glass: on iOS the navigation bar and its menus are SwiftUI's own, so they get Liquid Glass on iOS 26 (materials before). Cook mode's bottom toolbar is the `GlassToolbar` `expect`: the iOS actual publishes its state to the screen's `ScreenHandle`, and `ComposeScreen` floats `Glass/GlassToolbar.swift` over the screen's bottom edge. The overlay is part of the destination's SwiftUI view, so it moves with pushes and pops; the Android actual is a Material 3 floating toolbar. `GlassButton` and `GlassFab` are glass inside Compose content: Android actuals are Material 3, iOS ones embed SwiftUI through `NativeGlassFactory` (Kotlin interface, implemented by `iosApp/Glass/GlassFactory.swift`, passed to `IosApp.start`), with `glassEffect` / `.glass` / `.glassProminent` on iOS 26. New in-content native components follow the same split: `expect` composable, factory method, handle with `update`.

iOS native view layers (inside one screen's Compose content): Compose draws a screen into one Metal canvas, and an interop view (`UIKitView` / `UIKitViewController`) is a real `UIView` either fully under it or fully over it. By default it sits under the canvas behind a cut-out: Compose stacking works, but a clear background shows the window's background, not Compose content, so glass cannot sample anything. The glass views use `placedAsOverlay = true` (`glassInteropProperties`): clear backgrounds and `glassEffect` work, but the view covers every composable in its area, and `zIndex` and draw order do not move it. Compose `Dialog`, `Popup`, `ModalBottomSheet`, and menus are separate layers above it. Compose `graphicsLayer` alpha, scale, and rotation do not reach a native view; only its position and size do, so animate it in SwiftUI through the handle's `update`.

Where to use SwiftUI: chrome (bars, toolbars, sheets, toasts) belongs to the SwiftUI destination around the Compose screen. Publish its state from a Compose `actual` to the `ScreenHandle` and draw it in `ComposeScreen`, as `ScreenBar` and `GlassToolbar` do; such chrome moves with its screen on push and pop. Use an in-content interop view (above) only for small native pieces inside the page. Prefer an opaque, non-overlay view there.

`:packages:api-client` is generated by OpenAPI Generator (`kotlin`, `library=multiplatform`) from the committed spec into `build/generated/openapi`. Never edit or commit generated code. Fix generator issues with config options or templates in `packages/api-client/openapi/`. `CookbookApi(baseUrl, httpClient)` takes a caller-owned `HttpClient` (`defaultHttpClient()`: Android engine on Android, Darwin on iOS). Android SDK is not in devenv (the Nix store is read-only, so IDEA cannot add an emulator or platforms to it). Install it with IDEA / Android Studio's SDK Manager; IDEA writes `sdk.dir` to the gitignored `local.properties`, or set `ANDROID_HOME`. Without an SDK, `settings.gradle.kts` leaves out `:packages:api-client` and `:apps:mobile:*`, so the server build and `gradle test` still work. Android `compileSdk` (catalog `android-compileSdk` + `android-compileSdkMinor`, currently 37.1, in the mobile modules) follows the newest AndroidX/Compose requirement; install that platform in the SDK Manager.

### Mobile: running on a device

The app talks to one API origin, set at build time (Android `cookbook.apiUrl`, iOS `COOKBOOK_API_URL`; see Commands). The API listens on `0.0.0.0:8080`. Mobile login also sends the phone's browser to `WORKOS_MOBILE_REDIRECT_URI`, so that URL must be reachable from the phone and listed in WorkOS. Keep the app's API origin and the redirect URI on the same host.

| Setup                                                      | App API origin                                | `WORKOS_MOBILE_REDIRECT_URI`                                  | Notes                                                                                                                                 |
| ---------------------------------------------------------- | --------------------------------------------- | ------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------- |
| Android emulator                                           | `http://10.0.2.2:8080` (default)              | `http://localhost:8080/api/v1/auth/mobile/callback` (default) | Run `adb reverse tcp:8080 tcp:8080` so the emulator's browser reaches the redirect on `localhost`                                     |
| iOS simulator                                              | `http://127.0.0.1:8080` (default)             | default                                                       | Shares the Mac's network                                                                                                              |
| Android phone (USB or wireless adb)                        | `http://localhost:8080`                       | default                                                       | `adb reverse tcp:8080 tcp:8080`; rerun after reconnecting                                                                             |
| Phone on the same Wi-Fi                                    | `http://<mac>.local:8080` or the Mac's LAN IP | `http://<mac>.local:8080/api/v1/auth/mobile/callback`         | macOS firewall must allow the API. iOS asks for Local Network access. Guest or corporate Wi-Fi often blocks it                        |
| Any phone, any network (needed for login on an iOS device) | the tunnel's `https://` URL                   | `https://<tunnel>/api/v1/auth/mobile/callback`                | ngrok, `cloudflared tunnel`, or Tailscale Funnel to `localhost:8080`. Use a fixed tunnel name so the WorkOS redirect stays registered |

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

Step graph, ingredient and tool dictionaries, alternatives, search facts, and timing: [recipes.md](recipes.md). Migrations in `apps/api/src/main/resources/db/migration` (`V1__init.sql`, …). Production has applied them: never edit an existing migration (Flyway checks each file's checksum and the API refuses to start on a mismatch); add the next `V<n>__name.sql`. Live tables include `recipes` (`description`, `notes`, `visibility`, `owner_id`), the step graph (`recipe_nodes.key`), step swaps (`node_ingredient_alts`, `node_tool_alts`), `recipe_photos`, `recipe_step_comments` (keyed by `recipe_id` + `step_key`), sub-recipes (`node_ingredients.recipe_id`, `recipes.yield_*`) and `recipe_links` (see recipes.md, Sub-recipes and links). SeaweedFS (`weed mini`, data dir `.devenv/state/seaweed`, volume port `8081`, S3 port `8333`, identity `cookbook` / `cookbook`) starts with devenv. The server profile starts after Postgres and SeaweedFS. Ready check is `GET :9333/cluster/status`.

## Conventions

- JVM group: `com.bieniucieniu.cookbook`
- JS scope: `@cookbook`
- Do not add Gradle wrapper or Corepack
- UI change: verify in browser, not screenshot-only
- Do not invent extra packages
