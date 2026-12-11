# Agent instructions

Monorepo: Gradle (Kotlin/Native) + pnpm (JS). Native API at `apps/api`; JS apps under `apps/`.

```
apps/
  api       Kotlin/Native Ktor CIO   Gradle `:apps:api`
  web       Solid 2 start mode (SSR)  Vite+  pnpm `web`
  mobile    KMP + Compose MP app      Gradle `:apps:mobile:shared`, `:apps:mobile:androidApp`; Xcode `iosApp`
packages/
  api-client Generated cookbook API client (KMP, Ktor)  Gradle `:packages:api-client`
  workos    Native WorkOS client     Gradle `:packages:workos`
  s3        Native S3 client         Gradle `:packages:s3`
  storybook Solid Storybook          scans the monorepo  pnpm `@cookbook/storybook`
```

New JS app → `apps/<name>`. API stays `apps/api`. New shared lib → `packages/<name>`. `:packages:workos` is the WorkOS client. `:packages:s3` is the Native stand-in for `aws.sdk.kotlin:s3`.

## Tooling

Use [devenv](https://devenv.sh). `devenv shell` or `direnv allow`.

| Tool                                                   | Source       | Do not use                                                       |
| ------------------------------------------------------ | ------------ | ---------------------------------------------------------------- |
| JDK 25, Gradle 9, Node, pnpm 11, Postgres, Xcode clang | `devenv.nix` | `./gradlew`, Corepack, `packageManager` field, Netty, JVM server |

Kotlin/Native links with Xcode `clang`. devenv uses `stdenvNoCC`, so no Nix C toolchain is on `PATH`. It still unsets `DEVELOPER_DIR` and `SDKROOT` (the Nix Apple SDK hook sets them) so `xcrun` resolves Xcode.

Postgres: `devenv up` (or a profile that starts it). URL `postgresql://127.0.0.1:5432/cookbook`, user/password `cookbook`.

Server config: env read in `apps/api` (`embeddedServer(CIO)`). Env (do not commit secrets):

| Var                                   | Required  | Notes                                                                                                                                                                                                  |
| ------------------------------------- | --------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `DATABASE_URL`                        | no        | default `postgresql://127.0.0.1:5432/cookbook`                                                                                                                                                         |
| `DATABASE_USER` / `DATABASE_PASSWORD` | no        | default `cookbook`                                                                                                                                                                                     |
| `DATABASE_MAX_POOL_SIZE`              | no        | default `10`                                                                                                                                                                                           |
| `AUTO_MIGRATE`                        | no        | default `true`                                                                                                                                                                                         |
| `DATABASE_MIGRATIONS`                 | no        | default `apps/api/db/migrations`                                                                                                                                                                       |
| `WORKOS_CLIENT_ID`                    | for login | AuthKit client id                                                                                                                                                                                      |
| `WORKOS_API_KEY`                      | for login | WorkOS secret key. Login returns 503 when this or the client id is missing                                                                                                                             |
| `WORKOS_REDIRECT_URI`                 | no        | default `http://localhost:3000/api/v1/auth/callback`                                                                                                                                                   |
| `WORKOS_MOBILE_REDIRECT_URI`          | no        | default `http://localhost:8080/api/v1/auth/mobile/callback`. Add it to the WorkOS allowed redirect URIs. Must be reachable from the phone's browser: see Mobile, running on a device                                                  |
| `WORKOS_LOGOUT_RETURN_TO`             | no        | default `http://localhost:3000/`                                                                                                                                                                       |
| `WORKOS_API_BASE_URL`                 | no        | default `https://api.workos.com`                                                                                                                                                                       |
| `WORKOS_AUTHKIT_DOMAIN`               | for mcp   | AuthKit issuer, no trailing slash. `POST /api/v1/mcp` returns 503 when this, the client id, or the API key is missing                                                                                  |
| `MCP_RESOURCE_URL`                    | no        | default `http://127.0.0.1:8080/api/v1/mcp`. Access token `aud` must equal this string. Register it as a WorkOS Resource Indicator and set it as the default. Enable Client ID Metadata Documents       |
| `SESSION_TTL_SECONDS`                 | no        | default 7 days                                                                                                                                                                                         |
| `AGENT_TOKEN`                         | for agent | `Authorization: Bearer` maps to user `agent_local` / `agent@localhost`. The seed creates that user. A missing or wrong token does not open a session. This is the direct API bearer, not the MCP login |
| `S3_ENDPOINT`                         | no        | default `http://127.0.0.1:8333`                                                                                                                                                                        |
| `S3_BUCKET`                           | no        | default `cookbook`                                                                                                                                                                                     |
| `S3_ACCESS_KEY` / `S3_SECRET_KEY`     | no        | default `cookbook`                                                                                                                                                                                     |
| `PHOTO_MAX_BYTES`                     | no        | default `5242880`. Larger uploads return 400 before `putObject`                                                                                                                                        |

Commands:

- Server: `devenv --profile server up` (Postgres + SeaweedFS + Native Ktor CIO on `:8080`)
- Web only: `devenv tasks run web:dev` (Vite on `:3000`, server-rendered; the server calls the API at `API_ORIGIN`, default `http://127.0.0.1:8080`)
- Web: `devenv --profile web up` (Postgres + SeaweedFS + API + Vite on `:3000`, proxies `/api` → `:8080` unchanged)
- Storybook only: `devenv tasks run storybook:dev` (Storybook on `:6006`)
- Storybook: `devenv --profile storybook up` (Storybook process on `:6006`; Postgres and SeaweedFS still start)
- Web + Storybook: `devenv --profile web --profile storybook up` (`:3000` and `:6006`)
- All: `devenv --profile all up` (same as web)
- Manual: `gradle :apps:api:runDebugExecutableNative` / `pnpm --filter web dev`
- Seed: `seed` (devenv script; runs `apps/api/db/seed.sql` through psql against the running dev Postgres; safe to rerun). Keep it in step with `features/seed/Seed.kt` (it skips the photo). `gradle :apps:api:seed` is the Kotlin seed with the photo (debug binary arg `seed`; needs Postgres and the S3 gateway; does not start the HTTP server)
- Database shell: `pg` (devenv script; psql logged in as `cookbook` to the local `cookbook` database; extra args go to psql). Devenv `initialSQL` only applies the migrations in `apps/api/db/migrations` when Postgres first creates `.devenv/state/postgres`. To reset, stop devenv, delete that dir, run `devenv up`, then `seed`
- Tests: `gradle test` (`nativeTest` on `:apps:api`, `:packages:workos`, and `:packages:s3`)
- JS install: on devenv enter (`languages.javascript.pnpm.install.enable`)
- JS check: `pnpm exec vp check` (Oxfmt, Oxlint, typecheck). Dev and build stay `pnpm --filter web dev` / `build`. Those scripts call `vp`.
- API client: `pnpm --filter web generate-api` (Orval, `client: solid-start`). Needs the API up. Reads `GET /api/v1/swagger/documentation.json`.
- API spec snapshot: `api-spec` (devenv script; needs the API up). Writes `packages/api-client/openapi/cookbook-v1.json`. Commit it.
- API client: `gradle :packages:api-client:openApiGenerate` (also runs before every compile). Tests: `gradle :packages:api-client:testAndroidHostTest` / `iosSimulatorArm64Test`.
- Android: `gradle :apps:mobile:androidApp:assembleDebug` (APK in `apps/mobile/androidApp/build/outputs/apk/debug`). API origin: `cookbook.apiUrl` (`-P`, `~/.gradle/gradle.properties`, or root `local.properties`), default `http://10.0.2.2:8080` (the emulator's host alias). Becomes `BuildConfig.API_URL`. May be a comma-separated list: the first is the default, debug Settings offers all as presets.
- iOS: open `apps/mobile/iosApp/iosApp.xcodeproj` and run the `iosApp` scheme. Its build phase (`build-shared.sh`) runs `gradle :apps:mobile:shared:embedAndSignAppleFrameworkForXcode` through `direnv exec` (run `direnv allow` once). CLI: `xcodebuild -project apps/mobile/iosApp/iosApp.xcodeproj -scheme iosApp -destination 'platform=iOS Simulator,name=iPhone 17' build`. Run `xcodebuild` from a shell without devenv loaded; the Nix clang/ld wrappers on `PATH` break the link. API origin: `COOKBOOK_API_URL` (`apps/mobile/iosApp/Config/Cookbook.xcconfig`, default `http://127.0.0.1:8080`; override in the gitignored `Config/Local.xcconfig` or as `xcodebuild … COOKBOOK_API_URL=…`). It becomes the `CookbookApiUrl` Info.plist key. Comma-separated list works as on Android.
- Web production: `pnpm --filter web build`, then `pnpm --filter web start` (`node dist/server/node.js`, `PORT` default 3000; proxies `/api` to `API_ORIGIN`).
- Containers: `docker/api/Dockerfile` (native binary, `:8080`) and `docker/web/Dockerfile` (Node SSR, `:3000`), pushed to GHCR by `.github/workflows/{api,web}.yml`.
- Kubernetes: Helm chart `charts/cookbook` (API + web Deployments and Services, optional Ingress or Gateway API `httpRoute`: `/api` and `/.well-known` → API, rest → web; `image.digest` pins a tag). Production runs it from `bieniucieniu/infra` (`clusters/rpi/apps/cookbook/helmrelease.yaml`, Flux, chart read from this repo's `master`), so a chart change on `master` deploys. Postgres and S3 are external (`api.env`); secrets via `api.existingSecret` or `api.secretEnv`. `publicUrl` (or the first ingress host) derives the WorkOS redirect, logout and MCP resource URLs. `helm lint charts/cookbook`.

## Version catalogs

Never pin versions in app/package `build.gradle.kts` or workspace `package.json` files. Catalog only.

### JVM — `gradle/libs.versions.toml`

```kotlin
implementation(libs.ktor.serverCio)
implementation(libs.sqlx4k.postgres)
implementation(libs.sqlx4k.sqldelight)
alias(libs.plugins.kotlinMultiplatform)
alias(libs.plugins.sqldelight)
```

Add version → `[versions]`. Add dep → `[libraries]` or `[plugins]`. Then `libs.*`.

Gradle module: `include(":apps:api")` or `include(":packages:foo")` in `settings.gradle.kts`. Path = project path (`:packages:foo` → `packages/foo`).

Server layout: `app/`, `core/`, `features/`, `lib/` under `apps/api/src/commonMain/kotlin` (packages `com.bieniucieniu.cookbook.*`, no `com/...` dirs). `nativeMain` holds only `main.kt` (entry point, GC cap) and `lib/utils/posix.kt` (`actual` env, directory check, Curl engine for the `expect`s in `lib/utils/Platform.kt`). Native-only deps (`ktor-client-curl`, OpenSSL provider) stay on `nativeMain`. Host-only Kotlin/Native target named `native` (`embeddedServer` + CIO). DB: sqlx4k Postgres pool + SQLDelight (`generateAsync`, postgres dialect). `.sq` files live in `apps/api/src/commonMain/sqldelight` (SQLDelight 2 only generates from `commonMain`). Migrations: ordered `.sql` in `apps/api/db/migrations`, applied with sqlx4k `migrate()` on startup. No Hikari, no JDBC, no KSP. Do not add the official WorkOS SDK. It is JVM and OkHttp. Do not add `aws.sdk.kotlin:s3`. It is JVM.

`:packages:workos` mirrors the official SDK names for `userManagement`, `organizations`, `organizationMembership`, `sso`, `events`, and `auditLogs`, plus `Webhook.constructEvent`. The official artifact is JVM and OkHttp, so this package does not vendor it and does not generate the rest of the OpenAPI surface (directory sync, vault, pipes, widgets, radar, FGA). Methods are suspend. `:packages:s3` mirrors `putObject`, `getObject`, and `deleteObject` with path-style SigV4 and a `ByteArray` body. Both packages take a caller-owned Ktor `HttpClient` and do not construct or close it. `:apps:api` builds one `HttpClient(Curl)` and passes it to WorkOS and `S3Client`. The API closes that client on shutdown. Native CIO cannot open TLS, and WorkOS is HTTPS. `WorkOS.close()` does not close the shared client. Session rows and recipe grants stay in Postgres. The owner grants `read` or `write`. Delete and grant stay with the owner. A `private` recipe is hidden. A `public` recipe stays readable without a session. Recipe writes require a session. `AGENT_TOKEN` is a bearer session for `agent_local`. `POST /api/v1/mcp` is the remote MCP endpoint: one JSON-RPC body per request, JSON response, WorkOS AuthKit OAuth. Cursor points at `http://127.0.0.1:8080/api/v1/mcp` with no local process and no `AGENT_TOKEN`. The access token is an AuthKit RS256 JWT, verified in the API against `{WORKOS_AUTHKIT_DOMAIN}/oauth2/jwks` (issuer, `aud` = `MCP_RESOURCE_URL`, expiry; `features/mcp/AccessToken.kt`, cryptography-kotlin with prebuilt OpenSSL). There is no token introspection. In WorkOS, enable Client ID Metadata Documents and Dynamic Client Registration so MCP clients register themselves; no client id or secret goes in the client config. The signed-in WorkOS user is upserted and the tool runs as that user. Catalog stays open. Photos go to the SeaweedFS bucket `cookbook` at `photos/{storageKey}`. The browser talks to the API, not S3.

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

Every endpoint is under a version prefix: `/api/v1/...` (`ApiVersion.V1` in `apps/api/src/commonMain/kotlin/app/ApiVersion.kt`). `app/Routing.kt` mounts each feature inside `route(ApiVersion.V1)`. Only `/.well-known/oauth-*` stays at the host root, because OAuth discovery looks there. A breaking change ships as a new prefix (`/api/v2`) mounted next to v1, with its own `configureOpenApiRouting()`, so v1 clients keep working. Paths below are relative to the version prefix.

`/`, `/health`, public recipe reads, `GET /photos/{id}` for a public recipe, and catalog reads and writes are public. `/auth/*`, recipe writes, `POST /photos`, step comments, and `/recipes/{id}/grants` are not. OpenAPI is built at runtime from route `.describe {}` metadata (`ktor-server-routing-openapi`) and served as JSON at `GET /api/v1/swagger/documentation.json`. Each version's document lists only that version's routes. Native has no YAML serializer. That document is the cookbook API. Web generates a client from it with Orval (`apps/web/orval.config.ts`, `client: solid-start`: `query()` reads from `@solidjs/router`). UI is vendored from [solidx](https://github.com/bieniucieniu/solidx) `packages/kit` (Solid 2 on ui-sdk), not an npm import. Web is Solid 2 in start mode (`@solidjs/vite-plugin` with SSR) on `@solidjs/router` 2. Vite+ (`vp`) is the JS toolchain: dev, build, format, lint. Root `vite.config.ts` owns `lint` and `fmt`. Before editing `apps/web`, read [apps/web/AGENTS.md](../apps/web/AGENTS.md). JSX looks like React. Components run once and updates are fine-grained. Do not write React.

### JS — pnpm catalog in `pnpm-workspace.yaml`

```json
"solid-js": "catalog:"
```

Add version under `catalog:` in `pnpm-workspace.yaml`. `catalogMode: strict` — `pnpm add` without a catalog entry fails. Then `catalog:` in that package's `package.json`.

Workspace globs: `apps/*`, `packages/*`. Only dirs with `package.json` are pnpm packages. Kotlin dirs stay Gradle-only.

Internal JS packages: `"@cookbook/foo": "workspace:*"`. Name `@cookbook/<dir>`. App `apps/web` package name is `web`.

## Recipes

Step graph, ingredient and tool dictionaries, alternatives, search facts, and timing: [recipes.md](recipes.md). Migrations in `apps/api/db/migrations` (`0001_init.sql`, `0002_mobile_auth.sql`, …). Production has applied them: never edit an existing migration (sqlx4k checks each file's checksum and the API refuses to start on a mismatch); add the next numbered file, and list it in `devenv.nix` `initialSQL`. Live tables include `recipes` (`description`, `notes`, `visibility`, `owner_id`), the step graph (`recipe_nodes.key`), step swaps (`node_ingredient_alts`, `node_tool_alts`), `recipe_photos`, and `recipe_step_comments` (keyed by `recipe_id` + `step_key`). SeaweedFS (`weed mini`, data dir `.devenv/state/seaweed`, volume port `8081`, S3 port `8333`, identity `cookbook` / `cookbook`) starts with devenv. The server profile starts after Postgres and SeaweedFS. Ready check is `GET :9333/cluster/status`.

## Conventions

- JVM group: `com.bieniucieniu.cookbook`
- JS scope: `@cookbook`
- Do not add Gradle wrapper or Corepack
- UI change: verify in browser, not screenshot-only
- Do not invent extra packages
