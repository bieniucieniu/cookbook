{ pkgs, config, ... }:
let
  root = config.devenv.root;

  # Local dev database, same as services.postgres.initialDatabases below.
in
{
  # No C toolchain: Kotlin/Native links with Xcode clang, not a Nix wrapper.
  stdenv = pkgs.stdenvNoCC;

  # No global PGUSER: devenv's Postgres setup runs psql without -U, and on a fresh data dir the
  # `cookbook` role does not exist yet. `pg` and `seed` pass the user themselves.
  env = {
    PGHOST = "127.0.0.1";
    PGDATABASE = "cookbook";
  };

  packages = [
    pkgs.git
    pkgs.kotlin
    pkgs.kotlin-language-server
    pkgs.seaweedfs
    pkgs.jq
  ];

  languages.java =
    let
      jdkPackage = pkgs.zulu25;
    in
    {
      enable = true;
      jdk.package = jdkPackage;
      gradle = {
        enable = true;
        package = pkgs.gradle_9.override { java = jdkPackage; };
      };
      lsp.enable = false;
    };

  languages.javascript = {
    enable = true;
    package = pkgs.nodejs;
    pnpm = {
      enable = true;
      package = pkgs.pnpm;
      install.enable = true;
    };
  };

  processes.seaweed = {
    exec = /* bash */ ''
      set -eu
      dir="${root}/.devenv/state/seaweed"
      mkdir -p "$dir"
      cat > "$dir/s3.json" <<'EOF'
      {
        "identities": [
          {
            "name": "cookbook",
            "credentials": [
              {
                "accessKey": "cookbook",
                "secretKey": "cookbook"
              }
            ],
            "actions": ["Admin", "Read", "Write", "List", "Tagging"]
          }
        ]
      }
      EOF
      exec weed mini -dir "$dir" -volume.port 8081 -s3.port 8333 -s3.config "$dir/s3.json"
    '';
    ready = {
      http.get = {
        port = 9333;
        path = "/cluster/status";
      };
    };
  };

  services.postgres = {
    enable = true;
    listen_addresses = "127.0.0.1";
    port = 5432;
    initialDatabases = [
      {
        name = "cookbook";
        user = "cookbook";
        pass = "cookbook";
        # Runs once, as the superuser, when .devenv/state/postgres is created.
        # SET ROLE so the schema is owned by `cookbook`. The API's migrate() reapplies
        # every migration on start; every statement in them is `if not exists`.
        # Seed data is not loaded here; run `seed`.
        initialSQL = ''
          \set ON_ERROR_STOP on
          set role cookbook;

        ''
        + builtins.readFile ./apps/api/db/migrations/0001_init.sql
        + builtins.readFile ./apps/api/db/migrations/0002_mobile_auth.sql;
      }
    ];
  };

  # psql into the local dev database. Extra args go to psql (`pg -c 'select 1'`).
  scripts.pg.exec = ''
    PGUSER=cookbook PGPASSWORD=cookbook exec psql "$@"
  '';

  # Snapshot the running API's OpenAPI document for :packages:api-client.
  scripts.api-spec.exec = /* bash */ ''
    set -eu
    out="${root}/packages/api-client/openapi/cookbook-v1.json"
    curl -fsS "''${API_ORIGIN:-http://127.0.0.1:8080}/api/v1/swagger/documentation.json" | jq . > "$out.tmp"
    mv "$out.tmp" "$out"
    echo "wrote $out"
  '';

  # Load apps/api/db/seed.sql into the local dev database. Safe to rerun.
  scripts.seed.exec = /* bash */ ''
    set -eu
    PGUSER=cookbook PGPASSWORD=cookbook exec psql -v ON_ERROR_STOP=1 -q -f "${root}/apps/api/db/seed.sql"
  '';

  enterShell = /* bash */ ''
    unset DEVELOPER_DIR
    unset SDKROOT
    echo "java $(java -version 2>&1 | head -n 1)"
    echo "gradle $(gradle --version | awk '/^Gradle /{print $2; exit}')"
    echo "node $(node --version)"
    echo "pnpm $(pnpm --version)"
  '';

  enterTest = /* bash */ ''
    java -version
    gradle --version
    node --version
    pnpm --version
    gradle --version | grep -q 'Gradle 9'
    pnpm --version | grep -q '^11\.'
  '';

  profiles = {
    server = {
      module = {
        processes.server = {
          after = [
            "devenv:processes:postgres"
            "devenv:processes:seaweed"
          ];
          exec = /* bash */ ''
            set -eu
            unset DEVELOPER_DIR
            unset SDKROOT
            # devenv moves Postgres to a free port (PGPORT) when 5432 is taken; the API's
            # default URL is fixed to 5432, so pass the real one unless DATABASE_URL is set.
            export DATABASE_URL="''${DATABASE_URL:-postgresql://127.0.0.1:''${PGPORT:-5432}/cookbook}"
            cd "${root}"
            exec gradle :apps:api:runDebugExecutableNative
          '';
          ready = {
            http.get = {
              port = 8080;
              path = "/api/v1/health";
            };
            timeout = 600;
          };
        };
      };
    };
    web = {
      extends = [ "server" ];
      module = {
        processes.web = {
          after = [ "devenv:processes:server" ];
          exec = /* bash */ ''
            set -eu
            cd "${root}"
            exec pnpm --filter web dev
          '';
          ready = {
            http.get = {
              port = 3000;
              path = "/";
            };
          };
        };
      };
    };
    storybook = {
      module = {
        processes.storybook = {
          exec = /* bash */ ''
            set -eu
            cd "${root}"
            exec pnpm --filter @cookbook/storybook dev
          '';
          ready = {
            http.get = {
              port = 6006;
              path = "/";
            };
            timeout = 120;
          };
        };
      };
    };
    all = {
      extends = [ "web" ];
    };
  };
}
